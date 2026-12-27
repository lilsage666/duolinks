package main

import (
	"errors"
	"math"
	"sort"
	"time"
)

type CalPoint struct {
	Setting int     `json:"setting"`
	Output  float64 `json:"output"`
}
type CalProfile struct {
	DisplayID string     `json:"displayId"`
	Points    []CalPoint `json:"points"`
}
type calSample struct {
	Lux  float64
	Time time.Time
}
type Calibration struct {
	Active     bool        `json:"active"`
	Phase      string      `json:"phase"`
	SensorID   string      `json:"sensorId"`
	DisplayID  string      `json:"-"`
	Index      int         `json:"index"`
	Levels     []int       `json:"levels"`
	Original   int         `json:"-"`
	Samples    []calSample `json:"-"`
	Black      float64     `json:"-"`
	Points     []CalPoint  `json:"-"`
	Began      time.Time   `json:"-"`
	PhaseStart time.Time   `json:"-"`
	Deadline   time.Time   `json:"-"`
	Message    string      `json:"message"`
}

func (c *Calibration) addSample(v float64, now time.Time) {
	if !c.Active || now.Sub(c.PhaseStart) < 2*time.Second || now.After(c.Deadline) {
		return
	}
	if len(c.Samples) > 0 && now.Sub(c.Samples[len(c.Samples)-1].Time) < 700*time.Millisecond {
		return
	}
	c.Samples = append(c.Samples, calSample{v, now})
	if len(c.Samples) > 12 {
		c.Samples = c.Samples[len(c.Samples)-12:]
	}
}
func stableLux(rows []calSample) (float64, error) {
	if len(rows) < 3 || rows[len(rows)-1].Time.Sub(rows[0].Time) < 2*time.Second {
		return 0, errors.New("等待至少三次稳定读数")
	}
	if len(rows) > 5 {
		rows = rows[len(rows)-5:]
	}
	v := make([]float64, len(rows))
	for i, r := range rows {
		v[i] = r.Lux
	}
	sort.Float64s(v)
	med := v[len(v)/2]
	if v[len(v)-1]-v[0] > math.Max(.8, med*.12) {
		return 0, errors.New("读数不稳定；需固定手机位置及环境照度")
	}
	return med, nil
}
func calibratedProfile(id string, points []CalPoint) (CalProfile, error) {
	if id == "" || len(points) < 3 {
		return CalProfile{}, errors.New("校准点不足")
	}
	p := append([]CalPoint(nil), points...)
	for i, v := range p {
		if v.Output <= 0 || math.IsNaN(v.Output) || math.IsInf(v.Output, 0) || v.Setting < 1 || v.Setting > 100 {
			return CalProfile{}, errors.New("无效校准读数")
		}
		if i > 0 {
			if v.Setting <= p[i-1].Setting || v.Output < p[i-1].Output*.88 {
				return CalProfile{}, errors.New("输出不是单调增长，校准未保存")
			}
			if v.Output < p[i-1].Output {
				p[i].Output = p[i-1].Output
			}
		}
	}
	if p[len(p)-1].Output-p[0].Output < math.Max(.8, p[0].Output*.15) {
		return CalProfile{}, errors.New("屏幕亮度差异过小，校准未保存")
	}
	return CalProfile{DisplayID: id, Points: p}, nil
}
func profileMap(p CalProfile, nominal, lo, hi int) int {
	if len(p.Points) < 3 || lo >= hi {
		return nominal
	}
	ps := p.Points
	first, last := ps[0].Output, ps[len(ps)-1].Output
	if last <= first {
		return nominal
	}
	y := first + float64(nominal-lo)/float64(hi-lo)*(last-first)
	n := ps[len(ps)-1].Setting
	for i := 1; i < len(ps); i++ {
		if y <= ps[i].Output {
			span := ps[i].Output - ps[i-1].Output
			if span <= 0 {
				n = ps[i].Setting
			} else {
				t := clamp((y-ps[i-1].Output)/span, 0, 1)
				n = int(math.Round(float64(ps[i-1].Setting) + t*float64(ps[i].Setting-ps[i-1].Setting)))
			}
			break
		}
	}
	return int(clamp(float64(n), float64(lo), float64(hi)))
}
func calibrationLevels(min, max int) ([]int, error) {
	lo := min
	if lo < 20 {
		lo = 20
	}
	hi := max
	if hi > 100 {
		hi = 100
	}
	if hi-lo < 18 {
		return nil, errors.New("校准需要至少 18 个百分点的舒适范围，测试限定 20–100%")
	}
	return []int{lo, lo + (hi-lo)/3, lo + 2*(hi-lo)/3, hi}, nil
}
func (a *App) calStart(sensor string) error {
	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	if a.hold != nil {
		a.mu.Unlock()
		return errors.New("校准前须解除亮度锁定")
	}
	if a.cal.Active || a.recovery || a.presence.Recovery != nil || !a.alive || !a.haveLux || time.Since(a.lastSeen) > 12*time.Second {
		a.mu.Unlock()
		return errors.New("校准前须连接手机光感传感器")
	}
	found := false
	for _, r := range a.readings {
		if r.ID == sensor {
			found = true
			break
		}
	}
	if !found || sensor == "" {
		a.mu.Unlock()
		return errors.New("选择面向测试画面的光感传感器")
	}
	lo, hi, ok := a.offsets.bounds(a.min, a.max)
	if !ok {
		a.mu.Unlock()
		return errors.New("亮度范围无效；需重置偏移")
	}
	levels, e := calibrationLevels(lo, hi)
	q, set := a.queryFn, a.singleSetFn
	a.mu.Unlock()
	if e != nil {
		return e
	}
	if q == nil || set == nil {
		return errors.New("屏幕不支持背光校准")
	}
	d, e := q()
	if e != nil || d.Total != 1 || d.Count != 1 || d.Actual == nil || d.ID == "" {
		return errors.New("仅支持一台可读写背光的显示器，暂无法校准")
	}
	if quantized, ok := snapCalibration092(levels, d.Levels, lo, hi); !ok {
		return errors.New("当前亮度范围内没有四个可区分的背光档位")
	} else {
		levels = quantized
	}
	if a.warmth != nil {
		if e := a.warmth.pauseForCalibration(); e != nil {
			return errors.New("暖光未能恢复原始颜色，暂不可校准")
		}
	}
	original := *d.Actual
	now := time.Now()
	a.mu.Lock()
	// A calibration start permanently invalidates any previously captured remote input target.
	a.binding++
	a.manualSerial++
	a.cancelVoiceTicketLocked()
	a.cal = Calibration{Active: true, Phase: "black", SensorID: sensor, DisplayID: d.ID, Levels: levels, Original: original, Began: now, PhaseStart: now, Deadline: now.Add(55 * time.Second), Message: "固定手机位置；读数稳定后确认"}
	a.mu.Unlock()
	if a.saveRecovery != nil {
		if e = a.saveRecovery(d.ID, original); e != nil {
			a.mu.Lock()
			a.cal.Active = false
			a.mu.Unlock()
			return errors.New("无法保存恢复点，未改变亮度")
		}
	}
	if e = set(d.ID, levels[0]); e != nil {
		a.finishCalibrationLocked("无法设置测试亮度", false)
		return e
	}
	var observed DisplayState
	if a.queryFn != nil {
		observed, _ = a.queryFn()
	}
	a.mu.Lock()
	a.display = observed
	a.cal.PhaseStart = time.Now()
	a.cal.Deadline = time.Now().Add(55 * time.Second)
	a.cal.Samples = nil
	a.display.Actual = nil
	a.mu.Unlock()
	return nil
}
func (a *App) finishCalibrationLocked(message string, save bool) error {
	a.mu.Lock()
	c := a.cal
	if !c.Active {
		a.mu.Unlock()
		return nil
	}
	a.cal.Active = false
	a.cal.Phase = ""
	a.cal.Message = message
	a.cal.Samples = nil
	a.haveLux = false
	a.lastApply = time.Now()
	a.applied = -1
	set := a.singleSetFn
	a.mu.Unlock()
	var er error
	if set != nil {
		er = set(c.DisplayID, c.Original)
	} else {
		er = errors.New("无法恢复初始亮度")
	}
	if er == nil {
		if a.queryFn != nil {
			d, _ := a.queryFn()
			a.mu.Lock()
			a.display = d
			a.mu.Unlock()
		}
		if a.clearRecovery != nil {
			a.clearRecovery()
		}
	} else {
		a.mu.Lock()
		a.cal.Message = message + "；恢复失败，需手动恢复原亮度"
		a.mu.Unlock()
		return er
	}
	if save {
		p, e := calibratedProfile(c.DisplayID, c.Points)
		if e != nil {
			a.mu.Lock()
			a.cal.Message = e.Error()
			a.mu.Unlock()
			return e
		}
		if a.saveProfile != nil {
			if e = a.saveProfile(p); e != nil {
				a.mu.Lock()
				a.cal.Message = "校准未保存；已恢复原亮度"
				a.mu.Unlock()
				return e
			}
		}
		a.mu.Lock()
		a.profile = p
		a.cal.Message = "校准完成 · 已恢复原亮度"
		a.mu.Unlock()
	}
	return nil
}
func (a *App) calCancel(reason string) error {
	a.adjust.Lock()
	defer a.adjust.Unlock()
	return a.finishCalibrationLocked(reason, false)
}
func (a *App) calNext() error {
	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	c := a.cal
	if !c.Active {
		a.mu.Unlock()
		return errors.New("尚未开始校准")
	}
	if time.Now().After(c.Deadline) || time.Since(a.lastSeen) > 12*time.Second {
		a.mu.Unlock()
		return a.finishCalibrationLocked("超时或手机断开，已取消", false)
	}
	if len(c.Samples) > 0 && time.Since(c.Samples[len(c.Samples)-1].Time) > 12*time.Second {
		a.mu.Unlock()
		return errors.New("校准传感器读数已过期")
	}
	v, e := stableLux(c.Samples)
	if e != nil {
		a.cal.Message = e.Error()
		a.mu.Unlock()
		return e
	}
	now := time.Now()
	if c.Phase == "black" {
		a.cal.Black = v
		a.cal.Phase = "white"
		a.cal.Samples = nil
		a.cal.PhaseStart = now
		a.cal.Deadline = now.Add(55 * time.Second)
		a.cal.Message = "保持手机位置，等待读数稳定"
		a.mu.Unlock()
		return nil
	}
	diff := v - c.Black
	if diff < .3 {
		a.cal.Message = "白画面亮度增量不足；确认手机固定且光感面向屏幕后重新采集"
		a.cal.Phase = "black"
		a.cal.PhaseStart = now
		a.cal.Deadline = now.Add(55 * time.Second)
		a.cal.Samples = nil
		a.mu.Unlock()
		return errors.New("白黑差过小")
	}
	a.cal.Points = append(a.cal.Points, CalPoint{c.Levels[c.Index], diff})
	if c.Index+1 == len(c.Levels) {
		a.mu.Unlock()
		return a.finishCalibrationLocked("校准完成", true)
	}
	a.cal.Index++
	a.cal.Phase = "black"
	a.cal.Samples = nil
	a.cal.PhaseStart = now
	a.cal.Deadline = now.Add(55 * time.Second)
	a.cal.Message = "下一校准档位 · 等待读数稳定"
	target := a.cal.Levels[a.cal.Index]
	set := a.singleSetFn
	id := c.DisplayID
	a.mu.Unlock()
	if e = set(id, target); e != nil {
		a.finishCalibrationLocked("设定失败，已取消", false)
		return e
	}
	var observed DisplayState
	if a.queryFn != nil {
		observed, _ = a.queryFn()
	}
	a.mu.Lock()
	a.display = observed
	a.cal.PhaseStart = time.Now()
	a.cal.Deadline = time.Now().Add(55 * time.Second)
	a.cal.Samples = nil
	a.display.Actual = nil
	a.mu.Unlock()
	return nil
}
