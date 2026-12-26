package main

import (
	"errors"
	"math"
	"net/http"
	"net/url"
	"sync"
	"time"
)

const statsTTL = 7500 * time.Millisecond
const statsRetention = 30
const statsActiveIdle = 5 * time.Minute

type StatsStatus struct {
	Enabled       bool `json:"enabled"`
	RemoteEnabled bool `json:"remoteEnabled"`
}
type StatsLight struct {
	Minute  int     `json:"minute"`
	Lux     float64 `json:"lux"`
	Samples int     `json:"samples"`
}
type StatsHour struct {
	Hour                int `json:"hour"`
	ComputerSeconds     int `json:"computerSeconds"`
	PhoneOverlapSeconds int `json:"phoneOverlapSeconds"`
}
type StatsDay struct {
	Date                 string       `json:"date"`
	TimeZone             string       `json:"timeZone"`
	ComputerSeconds      int          `json:"computerSeconds"`
	PhoneOverlapSeconds  int          `json:"phoneOverlapSeconds"`
	CoverageSeconds      int          `json:"coverageSeconds"`
	PhoneObservedSeconds int          `json:"phoneObservedSeconds"`
	Light                []StatsLight `json:"light"`
	Hours                []StatsHour  `json:"hours"`
	Estimated            bool         `json:"estimated"`
}
type StatsDisk struct {
	Enabled bool                `json:"enabled"`
	Days    map[string]StatsDay `json:"days"`
}
type StatsController struct {
	mu                           sync.Mutex
	disk                         StatsDisk
	remote                       bool
	phoneAt, phoneSince          time.Time
	phoneInteractive, phoneOther bool
	lastTick, lastLight          time.Time
	lastActive                   bool
	lastSave                     time.Time
	dirty                        bool
	save                         func(StatsDisk) error
	err                          string
}

func newStats() *StatsController {
	return &StatsController{disk: StatsDisk{Days: map[string]StatsDay{}}}
}
func (s *StatsController) status(alive bool) StatsStatus {
	if s == nil {
		return StatsStatus{}
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	return StatsStatus{s.disk.Enabled, s.disk.Enabled && s.remote && alive}
}
func (s *StatsController) resetPhone() {
	if s == nil {
		return
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.phoneAt = time.Time{}
	s.phoneSince = time.Time{}
	s.phoneInteractive = false
	s.phoneOther = false
	s.remote = false
}
func (s *StatsController) setRemote(on bool) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	if on && !s.disk.Enabled {
		return errors.New("请先启用统计")
	}
	s.remote = on
	return nil
}
func (s *StatsController) saveLocked(now time.Time) error {
	if s.save == nil {
		return errors.New("统计存储不可用")
	}
	if e := s.save(s.disk); e != nil {
		s.err = "统计保存失败"
		s.lastSave = now
		return e
	}
	s.lastSave = now
	s.dirty = false
	s.err = ""
	return nil
}
func (s *StatsController) setEnabled(on bool, now time.Time) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.save == nil {
		return errors.New("统计存储不可用")
	}
	before := s.disk.Enabled
	s.disk.Enabled = on
	if e := s.saveLocked(now); e != nil {
		s.disk.Enabled = before
		return e
	}
	s.lastTick = time.Time{}
	s.lastLight = now
	s.lastActive = false
	s.phoneAt = time.Time{}
	s.phoneSince = time.Time{}
	s.phoneInteractive = false
	s.phoneOther = false
	if !on {
		s.remote = false
	}
	return nil
}
func (s *StatsController) clear(now time.Time) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	old := s.disk.Days
	s.disk.Days = map[string]StatsDay{}
	if e := s.saveLocked(now); e != nil {
		s.disk.Days = old
		return e
	}
	s.lastTick = time.Time{}
	s.lastLight = now
	s.lastActive = false
	s.phoneAt = time.Time{}
	s.phoneSince = time.Time{}
	return nil
}
func localDate(t time.Time) string { return t.Format("2006-01-02") }
func statsDateValid(date string, now time.Time) bool {
	d, e := time.ParseInLocation("2006-01-02", date, now.Location())
	return e == nil && date == localDate(d) && date >= localDate(now.AddDate(0, 0, -statsRetention+1)) && date <= localDate(now)
}
func statsZone(t time.Time) string {
	name, _ := t.Zone()
	if name == "" {
		name = t.Location().String()
	}
	return name
}
func blankStatsDay(date string, now time.Time) StatsDay {
	d := StatsDay{Date: date, TimeZone: statsZone(now), Light: []StatsLight{}, Hours: make([]StatsHour, 24), Estimated: true}
	for i := range d.Hours {
		d.Hours[i].Hour = i
	}
	return d
}
func (s *StatsController) pruneLocked(now time.Time) {
	for k := range s.disk.Days {
		if !statsDateValid(k, now) {
			delete(s.disk.Days, k)
			s.dirty = true
		}
	}
}
func (s *StatsController) load(d StatsDisk, now time.Time) {
	// Parse only bounded aggregate file. Invalid rows are discarded without exposure.
	s.mu.Lock()
	defer s.mu.Unlock()
	s.disk.Enabled = d.Enabled
	for key, x := range d.Days {
		if !statsDateValid(key, now) || x.Date != key || len(x.Hours) != 24 || len(x.Light) > 288 || x.ComputerSeconds < 0 || x.PhoneOverlapSeconds < 0 || x.PhoneOverlapSeconds > x.ComputerSeconds || x.CoverageSeconds < 0 || x.CoverageSeconds > 90000 || x.ComputerSeconds > x.CoverageSeconds || x.PhoneObservedSeconds < 0 || x.PhoneObservedSeconds > x.ComputerSeconds || x.PhoneOverlapSeconds > x.PhoneObservedSeconds {
			continue
		}
		ok := true
		cs, ps := 0, 0
		for i, h := range x.Hours {
			if h.Hour != i || h.ComputerSeconds < 0 || h.ComputerSeconds > 7200 || h.PhoneOverlapSeconds < 0 || h.PhoneOverlapSeconds > h.ComputerSeconds {
				ok = false
			}
			cs += h.ComputerSeconds
			ps += h.PhoneOverlapSeconds
		}
		if cs != x.ComputerSeconds || ps != x.PhoneOverlapSeconds {
			ok = false
		}
		last := -1
		for _, l := range x.Light {
			if l.Minute <= last || l.Minute < 0 || l.Minute > 1435 || l.Minute%5 != 0 || l.Samples < 1 || l.Samples > 10000 || !statsLuxValid(l.Lux) {
				ok = false
			}
			last = l.Minute
		}
		if ok {
			x.Estimated = true
			x.TimeZone = statsZone(now)
			s.disk.Days[key] = x
		}
	}
	if len(d.Days) != len(s.disk.Days) {
		s.dirty = true
	}
}
func statsLuxValid(v float64) bool { return v >= 0 && v <= 1e6 && !math.IsNaN(v) && !math.IsInf(v, 0) }
func (s *StatsController) markPhone(now time.Time, interactive, other bool) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	if !s.disk.Enabled {
		return errors.New("电脑统计未开启")
	}
	if !interactive && other {
		return errors.New("手机状态无效")
	}
	if !interactive {
		s.phoneAt = time.Time{}
		s.phoneSince = time.Time{}
		s.phoneInteractive = false
		s.phoneOther = false
		return nil
	}
	// Only phone-supplied opted-in screen-state category, no package names or events.
	if s.phoneAt.IsZero() || now.Before(s.phoneAt) || now.Sub(s.phoneAt) > statsTTL || !s.phoneInteractive || s.phoneOther != other {
		s.phoneSince = now
	}
	s.phoneAt = now
	s.phoneInteractive = interactive
	s.phoneOther = other
	return nil
}
func (s *StatsController) snapshot(date string, now time.Time) (StatsDay, bool) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if date == "" {
		date = localDate(now)
	}
	if !statsDateValid(date, now) {
		return StatsDay{}, false
	}
	if x, ok := s.disk.Days[date]; ok {
		x.Hours = append([]StatsHour{}, x.Hours...)
		x.Light = append([]StatsLight{}, x.Light...)
		return x, true
	}
	return blankStatsDay(date, now), true
}
func (s *StatsController) tick(now time.Time, session, active, alive bool, lux *float64, luxAt time.Time) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if !s.disk.Enabled {
		return
	}
	s.pruneLocked(now)
	// Only exact observed whole one-second intervals. Long suspend, clock reversal,
	// missing previous endpoint, and unknown lock state produce no usage.
	elapsed := now.Sub(s.lastTick)
	if !s.lastTick.IsZero() && elapsed >= time.Second && elapsed <= 2500*time.Millisecond {
		secs := int(elapsed / time.Second)
		for i := 0; i < secs; i++ {
			at := s.lastTick.Add(time.Duration(i) * time.Second)
			key := localDate(at)
			d, ok := s.disk.Days[key]
			if !ok {
				d = blankStatsDay(key, at)
			}
			if d.CoverageSeconds < 90000 {
				d.CoverageSeconds++
			}
			if session && active && s.lastActive && d.ComputerSeconds < 90000 {
				hour := at.Hour()
				if d.Hours[hour].ComputerSeconds < 7200 {
					d.ComputerSeconds++
					d.Hours[hour].ComputerSeconds++
					if alive && s.phoneInteractive && !s.phoneAt.IsZero() && !at.Before(s.phoneSince) && now.Sub(s.phoneAt) >= 0 && now.Sub(s.phoneAt) <= statsTTL {
						d.PhoneObservedSeconds++
						if s.phoneOther {
							d.PhoneOverlapSeconds++
							d.Hours[hour].PhoneOverlapSeconds++
						}
					}
				}
			}
			s.disk.Days[key] = d
			s.dirty = true
		}
		s.lastTick = s.lastTick.Add(time.Duration(secs) * time.Second)
	} else if s.lastTick.IsZero() || elapsed < 0 || elapsed > 2500*time.Millisecond {
		s.lastTick = now
	}
	s.lastActive = session && active
	if alive && lux != nil && statsLuxValid(*lux) && !luxAt.IsZero() && luxAt.After(s.lastLight) && now.Sub(luxAt) >= 0 && now.Sub(luxAt) <= 12*time.Second {
		key := localDate(luxAt)
		if statsDateValid(key, now) {
			d, ok := s.disk.Days[key]
			if !ok {
				d = blankStatsDay(key, luxAt)
			}
			minute := (luxAt.Hour()*60 + luxAt.Minute()) / 5 * 5
			found := false
			for i := range d.Light {
				l := &d.Light[i]
				if l.Minute == minute {
					if l.Samples < 10000 {
						l.Lux += (*lux - l.Lux) / float64(l.Samples+1)
						l.Samples++
					}
					found = true
					break
				}
			}
			if !found && len(d.Light) < 288 {
				l := StatsLight{minute, *lux, 1}
				i := 0
				for i < len(d.Light) && d.Light[i].Minute < minute {
					i++
				}
				d.Light = append(d.Light, StatsLight{})
				copy(d.Light[i+1:], d.Light[i:])
				d.Light[i] = l
			}
			s.disk.Days[key] = d
			s.dirty = true
			s.lastLight = luxAt
		}
	}
	if s.dirty && (s.lastSave.IsZero() || now.Sub(s.lastSave) >= 30*time.Second || now.Before(s.lastSave)) {
		_ = s.saveLocked(now)
	}
}
func (s *StatsController) retain(now time.Time) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.pruneLocked(now)
	if s.dirty && (s.lastSave.IsZero() || now.Sub(s.lastSave) > 30*time.Second) {
		_ = s.saveLocked(now)
	}
}
func (s *StatsController) flush(now time.Time) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.dirty && s.disk.Enabled {
		_ = s.saveLocked(now)
	}
}
func (a *App) statsHTTP(w http.ResponseWriter, r *http.Request, tok string, generation uint64) {
	a.mu.Lock()
	alive := a.alive && a.token == tok && a.epoch == generation
	s := a.stats
	now := a.clock()
	a.mu.Unlock()
	if !alive || s == nil {
		fail(w, 403, "统计不可用")
		return
	}
	switch r.URL.Path {
	case "/v11/stats":
		if r.Method != "GET" {
			fail(w, 405, "method not allowed")
			return
		}
		if !s.status(alive).RemoteEnabled {
			fail(w, 403, "未授权手机查看统计")
			return
		}
		vals, e := url.ParseQuery(r.URL.RawQuery)
		if e != nil || len(vals) > 1 || len(vals) > 0 && len(vals["date"]) != 1 {
			fail(w, 400, "日期无效")
			return
		}
		d, ok := s.snapshot(vals.Get("date"), now)
		if !ok {
			fail(w, 400, "日期超出保留范围")
			return
		}
		a.mu.Lock()
		still := a.alive && a.token == tok && a.epoch == generation
		a.mu.Unlock()
		if !s.status(still).RemoteEnabled {
			fail(w, 403, "未授权手机查看统计")
			return
		}
		reply(w, 200, map[string]any{"ok": true, "date": d.Date, "timeZone": d.TimeZone, "computerSeconds": d.ComputerSeconds, "phoneOverlapSeconds": d.PhoneOverlapSeconds, "coverageSeconds": d.CoverageSeconds, "phoneObservedSeconds": d.PhoneObservedSeconds, "light": d.Light, "hours": d.Hours, "estimated": true})
	case "/v11/stats/presence":
		if r.Method != "POST" {
			fail(w, 405, "method not allowed")
			return
		}
		var p struct {
			Interactive *bool `json:"interactive"`
			OtherApp    *bool `json:"otherApp"`
		}
		if !smallJSON(w, r, &p) {
			return
		}
		if p.Interactive == nil || p.OtherApp == nil || (!*p.Interactive && *p.OtherApp) {
			fail(w, 400, "手机状态无效")
			return
		}
		a.mu.Lock()
		defer a.mu.Unlock()
		if !a.alive || a.token != tok || a.epoch != generation {
			fail(w, 403, "未授权")
			return
		}
		if e := s.markPhone(now, *p.Interactive, *p.OtherApp); e != nil {
			fail(w, 403, e.Error())
			return
		}
		a.peer.mark(now)
		reply(w, 200, map[string]any{"ok": true})
	}
}
