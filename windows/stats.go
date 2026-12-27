package main

import (
	"errors"
	"math"
	"net/http"
	"net/url"
	"sort"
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

// These optional aggregates are absent for history without valid idle observations.
type StatsIdle struct {
	PCIdleSeconds            *int `json:"pcIdleSeconds,omitempty"`
	IdleObservedSeconds      *int `json:"idleObservedSeconds,omitempty"`
	EstimatedSlackingSeconds *int `json:"estimatedSlackingSeconds,omitempty"`
}

func intValue(p *int) int {
	if p == nil {
		return 0
	}
	return *p
}
func statInt(v int) *int { return &v }
func (x *StatsIdle) record(idle bool, phone int) {
	observed := intValue(x.IdleObservedSeconds) + 1
	n := intValue(x.PCIdleSeconds)
	if idle {
		n++
	}
	x.IdleObservedSeconds = statInt(observed)
	x.PCIdleSeconds = statInt(n)
	x.EstimatedSlackingSeconds = statInt(phone + n)
}
func (x *StatsIdle) updatePhone(phone int) {
	if x.IdleObservedSeconds != nil {
		x.EstimatedSlackingSeconds = statInt(phone + intValue(x.PCIdleSeconds))
	}
}
func (x StatsIdle) valid(phone, computer, capacity int) bool {
	if x.IdleObservedSeconds == nil {
		return x.PCIdleSeconds == nil && x.EstimatedSlackingSeconds == nil
	}
	return x.PCIdleSeconds != nil && x.EstimatedSlackingSeconds != nil &&
		*x.IdleObservedSeconds > 0 && *x.IdleObservedSeconds <= capacity &&
		*x.PCIdleSeconds >= 0 && *x.PCIdleSeconds <= *x.IdleObservedSeconds &&
		*x.PCIdleSeconds <= capacity-computer && *x.EstimatedSlackingSeconds == phone+*x.PCIdleSeconds
}

type StatsHour struct {
	StatsIdle
	Hour                int `json:"hour"`
	ComputerSeconds     int `json:"computerSeconds"`
	PhoneOverlapSeconds int `json:"phoneOverlapSeconds"`
}
type StatsPhoneHour struct {
	Hour                 int `json:"hour"`
	PhoneObservedSeconds int `json:"phoneObservedSeconds"`
	PhoneOverlapSeconds  int `json:"phoneOverlapSeconds"`
}
type StatsPhone struct {
	ID                   string           `json:"id"`
	Name                 string           `json:"name"`
	PhoneObservedSeconds int              `json:"phoneObservedSeconds"`
	PhoneOverlapSeconds  int              `json:"phoneOverlapSeconds"`
	Hours                []StatsPhoneHour `json:"hours"`
}

const statsDeviceLimit = 16

type statsPhoneState struct {
	at, since time.Time
	other     bool
}
type StatsDay struct {
	StatsIdle
	Date                          string       `json:"date"`
	TimeZone                      string       `json:"timeZone"`
	ComputerSeconds               int          `json:"computerSeconds"`
	PhoneOverlapSeconds           int          `json:"phoneOverlapSeconds"`
	CoverageSeconds               int          `json:"coverageSeconds"`
	PhoneObservedSeconds          int          `json:"phoneObservedSeconds"`
	Light                         []StatsLight `json:"light"`
	Hours                         []StatsHour  `json:"hours"`
	Phones                        []StatsPhone `json:"phones,omitempty"`
	UnassignedPhoneOverlapSeconds *int         `json:"unassignedPhoneOverlapSeconds,omitempty"`
	Estimated                     bool         `json:"estimated"`
}
type StatsDisk struct {
	Enabled bool                `json:"enabled"`
	Days    map[string]StatsDay `json:"days"`
}
type statsNamedPhoneState struct {
	statsPhoneState
	name string
}
type StatsController struct {
	mu                           sync.Mutex
	disk                         StatsDisk
	remote                       bool
	phoneAt, phoneSince          time.Time
	phoneInteractive, phoneOther bool
	phones                       map[string]statsNamedPhoneState
	lastTick, lastLight          time.Time
	lastActive                   bool
	lastIdleKnown, lastIdleHigh  bool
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
	s.phones = nil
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
	s.lastIdleKnown, s.lastIdleHigh = false, false
	s.phoneAt = time.Time{}
	s.phoneSince = time.Time{}
	s.phoneInteractive = false
	s.phoneOther = false
	s.phones = nil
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
	s.lastIdleKnown, s.lastIdleHigh = false, false
	s.phoneAt = time.Time{}
	s.phoneSince = time.Time{}
	s.phones = nil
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
			// Validate additive extension independently, retaining legitimate legacy history.
			idleOK := x.StatsIdle.valid(x.PhoneOverlapSeconds, x.ComputerSeconds, x.CoverageSeconds)
			observed, idle := 0, 0
			for _, h := range x.Hours {
				idleOK = idleOK && h.StatsIdle.valid(h.PhoneOverlapSeconds, h.ComputerSeconds, 7200)
				observed += intValue(h.IdleObservedSeconds)
				idle += intValue(h.PCIdleSeconds)
			}
			if !idleOK || observed != intValue(x.IdleObservedSeconds) || idle != intValue(x.PCIdleSeconds) {
				x.StatsIdle = StatsIdle{}
				for i := range x.Hours {
					x.Hours[i].StatsIdle = StatsIdle{}
				}
				s.dirty = true
			}
			if !validStatsPhones(x) {
				x.Phones = nil
				x.UnassignedPhoneOverlapSeconds = statInt(x.PhoneOverlapSeconds)
				s.dirty = true
			} else if len(x.Phones) == 0 && x.UnassignedPhoneOverlapSeconds == nil && x.PhoneObservedSeconds > 0 {
				// Retain legacy phone totals without claiming identification.
				x.UnassignedPhoneOverlapSeconds = statInt(x.PhoneOverlapSeconds)
				s.dirty = true
			}
			x.Estimated = true
			x.TimeZone = statsZone(now)
			s.disk.Days[key] = x
		}
	}
	if len(d.Days) != len(s.disk.Days) {
		s.dirty = true
	}
}

// Sleep/hibernate adds to the inclusive clock only. Allow small timer granularity,
// but reject gaps over 2.5 s or an unavailable/invalid clock.
func statsContinuousAwake(awake, full uint64) bool {
	if full < 7500000 || full > 25000000 || awake > full+250000 {
		return false
	}
	return full <= awake+250000
}
func absStatsDuration(v time.Duration) time.Duration {
	if v < 0 {
		return -v
	}
	return v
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
		x.Phones = append([]StatsPhone(nil), x.Phones...)
		for i := range x.Phones {
			x.Phones[i].Hours = append([]StatsPhoneHour(nil), x.Phones[i].Hours...)
		}
		if x.UnassignedPhoneOverlapSeconds != nil {
			x.UnassignedPhoneOverlapSeconds = statInt(*x.UnassignedPhoneOverlapSeconds)
		}
		return x, true
	}
	return blankStatsDay(date, now), true
}
func (s *StatsController) tick(now time.Time, session, active, alive bool, lux *float64, luxAt time.Time) {
	s.tickObserved(now, session, active, alive, lux, luxAt, false, false, true)
}

// awakeInterval certifies uninterrupted awake time between consecutive samples.
// idleKnown and idleHigh describe the current unlocked active session sample.
func (s *StatsController) tickObserved(now time.Time, session, active, alive bool, lux *float64, luxAt time.Time, idleKnown, idleHigh, awakeInterval bool) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if !s.disk.Enabled {
		return
	}
	s.pruneLocked(now)
	// Only exact observed whole one-second intervals. Long suspend, clock reversal,
	// missing previous endpoint, and unknown lock state produce no usage.
	elapsed := now.Sub(s.lastTick)
	// Every usage/coverage category requires a certified awake interval, not
	// just the optional idle estimate. Compare wall and monotonic clocks.
	// On an invalid segment reset the cursor: no later sample may backfill it.
	wall := time.Duration(0)
	if !s.lastTick.IsZero() {
		wall = time.Duration(now.UnixNano() - s.lastTick.UnixNano())
	}
	validClock := awakeInterval && wall >= 0 && wall <= 2500*time.Millisecond && absStatsDuration(wall-elapsed) <= 250*time.Millisecond
	if !s.lastTick.IsZero() && elapsed >= time.Second && elapsed <= 2500*time.Millisecond && validClock && wall >= time.Second {
		secs := int(elapsed / time.Second)
		idleSample := session && idleKnown && s.lastIdleKnown
		high := idleSample && idleHigh && s.lastIdleHigh && !active && !s.lastActive
		for i := 0; i < secs; i++ {
			at := s.lastTick.Add(time.Duration(i) * time.Second)
			key := localDate(at)
			d, ok := s.disk.Days[key]
			if !ok {
				d = blankStatsDay(key, at)
			}
			coverageAdded := d.CoverageSeconds < 90000
			if coverageAdded {
				d.CoverageSeconds++
			}
			if session && active && s.lastActive && d.ComputerSeconds < 90000 {
				hour := at.Hour()
				if d.Hours[hour].ComputerSeconds < 7200 {
					d.ComputerSeconds++
					d.Hours[hour].ComputerSeconds++
					if alive {
						observed, overlap, unidentified := s.recordPhonesLocked(&d, hour, at, now)
						if observed {
							d.PhoneObservedSeconds++
						}
						if overlap {
							d.PhoneOverlapSeconds++
							d.Hours[hour].PhoneOverlapSeconds++
							d.StatsIdle.updatePhone(d.PhoneOverlapSeconds)
							d.Hours[hour].StatsIdle.updatePhone(d.Hours[hour].PhoneOverlapSeconds)
							if unidentified {
								d.UnassignedPhoneOverlapSeconds = statInt(intValue(d.UnassignedPhoneOverlapSeconds) + 1)
							}
						}
					}
				}
			}
			// Classifies only the interval AFTER both endpoints meet the idle
			// threshold. Zero is meaningful only for an actually observed interval.
			hour := at.Hour()
			h := &d.Hours[hour]
			if coverageAdded && idleSample && intValue(d.IdleObservedSeconds) < d.CoverageSeconds &&
				intValue(h.IdleObservedSeconds) < 7200 &&
				(!high || intValue(d.PCIdleSeconds)+d.ComputerSeconds < d.CoverageSeconds &&
					intValue(h.PCIdleSeconds)+h.ComputerSeconds < 7200) {
				d.StatsIdle.record(high, d.PhoneOverlapSeconds)
				h.StatsIdle.record(high, h.PhoneOverlapSeconds)
			}
			s.disk.Days[key] = d
			s.dirty = true
		}
		s.lastTick = s.lastTick.Add(time.Duration(secs) * time.Second)
	} else if s.lastTick.IsZero() || elapsed < 0 || elapsed > 2500*time.Millisecond || !validClock || elapsed >= time.Second && wall < time.Second {
		s.lastTick = now
	}
	s.lastActive = session && active
	s.lastIdleKnown = session && idleKnown
	s.lastIdleHigh = session && idleKnown && idleHigh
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
	actor, identified := actorOf91(r)
	switch r.URL.Path {
	case "/v11/stats":
		if r.Method != "GET" {
			fail(w, 405, "method not allowed")
			return
		}
		if !s.status(alive).Enabled || (identified && !actor.Grants.Stats) || (!identified && !s.status(alive).RemoteEnabled) {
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
		if !still || !s.status(still).Enabled || (identified && !actor.Grants.Stats) || (!identified && !s.status(still).RemoteEnabled) {
			fail(w, 403, "未授权手机查看统计")
			return
		}
		response := map[string]any{"ok": true, "date": d.Date, "timeZone": d.TimeZone, "computerSeconds": d.ComputerSeconds, "phoneOverlapSeconds": d.PhoneOverlapSeconds, "coverageSeconds": d.CoverageSeconds, "phoneObservedSeconds": d.PhoneObservedSeconds, "light": d.Light, "hours": d.Hours, "estimated": true}
		if d.IdleObservedSeconds != nil {
			response["pcIdleSeconds"] = *d.PCIdleSeconds
			response["idleObservedSeconds"] = *d.IdleObservedSeconds
			response["estimatedSlackingSeconds"] = *d.EstimatedSlackingSeconds
		}
		// A stats grant allows PC totals; a device sees only its own identifiable row.
		if identified {
			var own []StatsPhone
			for _, row := range d.Phones {
				if row.ID == actor.ID {
					own = append(own, row)
				}
			}
			if own != nil {
				response["phones"] = own
			}
		}
		if d.UnassignedPhoneOverlapSeconds != nil {
			response["unassignedPhoneOverlapSeconds"] = *d.UnassignedPhoneOverlapSeconds
		}
		reply(w, 200, response)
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
		var err error
		if identified {
			if a.multi91 == nil {
				fail(w, 403, "未授权")
				return
			}
			idx := a.multi91.find91(actor.ID)
			if idx < 0 {
				fail(w, 403, "未授权")
				return
			}
			err = s.markPhoneDevice(actor.ID, a.multi91.Devices[idx].Name, now, *p.Interactive, *p.OtherApp)
		} else {
			err = s.markPhone(now, *p.Interactive, *p.OtherApp)
		}
		if err != nil {
			fail(w, 403, err.Error())
			return
		}
		if !identified || actor.Primary {
			a.peer.mark(now)
		}
		reply(w, 200, map[string]any{"ok": true})
	}
}

func (s *StatsController) markPhoneDevice(id, name string, now time.Time, interactive, other bool) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	if !s.disk.Enabled {
		return errors.New("电脑统计未开启")
	}
	if !(validID91(id) || id == legacy91) || cleanName91(name) == "" || (!interactive && other) {
		return errors.New("手机状态无效")
	}
	if !interactive {
		delete(s.phones, id)
		return nil
	}
	if s.phones == nil {
		s.phones = make(map[string]statsNamedPhoneState)
	}
	for k, v := range s.phones {
		if now.Sub(v.at) > statsTTL || now.Before(v.at) {
			delete(s.phones, k)
		}
	}
	v, exists := s.phones[id]
	if !exists && len(s.phones) >= 2 {
		return errors.New("手机状态无效")
	}
	if !exists || v.other != other || v.at.IsZero() {
		v.since = now
	}
	v.at = now
	v.other = other
	v.name = name
	s.phones[id] = v
	return nil
}
func (s *StatsController) resetPhoneDevice(id string) {
	if s == nil {
		return
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	delete(s.phones, id)
}
func (v statsPhoneState) validAt(at, now time.Time) bool {
	return !v.at.IsZero() && !at.Before(v.since) && !now.Before(v.at) && now.Sub(v.at) <= statsTTL
}

// record phones independently, but aggregate overlap/observation as a union.
func (s *StatsController) recordPhonesLocked(d *StatsDay, hour int, at, now time.Time) (observed, overlap, unidentified bool) {
	old := statsPhoneState{at: s.phoneAt, since: s.phoneSince, other: s.phoneOther}
	if s.phoneInteractive && old.validAt(at, now) {
		observed = true
		overlap = old.other
		unidentified = old.other
	}
	knownOverlap := false
	ids := make([]string, 0, len(s.phones))
	for id := range s.phones {
		ids = append(ids, id)
	}
	sort.Strings(ids)
	for _, id := range ids {
		v := s.phones[id]
		if !v.validAt(at, now) {
			continue
		}
		observed = true
		overlap = overlap || v.other
		idx := -1
		for i, row := range d.Phones {
			if row.ID == id {
				idx = i
				break
			}
		}
		if idx < 0 {
			if len(d.Phones) >= statsDeviceLimit {
				unidentified = unidentified || v.other
				continue
			}
			row := StatsPhone{ID: id, Name: v.name, Hours: make([]StatsPhoneHour, 24)}
			for i := range row.Hours {
				row.Hours[i].Hour = i
			}
			d.Phones = append(d.Phones, row)
			idx = len(d.Phones) - 1
		}
		row := &d.Phones[idx]
		row.Name = v.name
		h := &row.Hours[hour]
		row.PhoneObservedSeconds++
		h.PhoneObservedSeconds++
		if v.other {
			row.PhoneOverlapSeconds++
			h.PhoneOverlapSeconds++
			knownOverlap = true
		}
	}
	unidentified = unidentified && !knownOverlap
	return
}
func validStatsPhones(d StatsDay) bool {
	if len(d.Phones) > statsDeviceLimit || d.UnassignedPhoneOverlapSeconds != nil && (intValue(d.UnassignedPhoneOverlapSeconds) < 0 || intValue(d.UnassignedPhoneOverlapSeconds) > d.PhoneOverlapSeconds) {
		return false
	}
	seen := map[string]bool{}
	sum := intValue(d.UnassignedPhoneOverlapSeconds)
	for _, row := range d.Phones {
		if (!(validID91(row.ID) || row.ID == legacy91)) || cleanName91(row.Name) == "" || seen[row.ID] || len(row.Hours) != 24 || row.PhoneObservedSeconds < 1 || row.PhoneObservedSeconds > d.PhoneObservedSeconds || row.PhoneOverlapSeconds < 0 || row.PhoneOverlapSeconds > d.PhoneOverlapSeconds || row.PhoneOverlapSeconds > row.PhoneObservedSeconds {
			return false
		}
		seen[row.ID] = true
		obs, ov := 0, 0
		for i, h := range row.Hours {
			if h.Hour != i || h.PhoneObservedSeconds < 0 || h.PhoneObservedSeconds > d.Hours[i].ComputerSeconds || h.PhoneOverlapSeconds < 0 || h.PhoneOverlapSeconds > d.Hours[i].PhoneOverlapSeconds || h.PhoneOverlapSeconds > h.PhoneObservedSeconds {
				return false
			}
			obs += h.PhoneObservedSeconds
			ov += h.PhoneOverlapSeconds
		}
		if obs != row.PhoneObservedSeconds || ov != row.PhoneOverlapSeconds {
			return false
		}
		sum += row.PhoneOverlapSeconds
	}
	return len(d.Phones) == 0 && d.UnassignedPhoneOverlapSeconds == nil || sum >= d.PhoneOverlapSeconds
}
