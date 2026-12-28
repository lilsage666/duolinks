package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"math"
	"net/http"
	"net/url"
	"strconv"
	"strings"
	"sync"
	"time"
	_ "time/tzdata"
	"unicode"
)

const forecastHost = "api.open-meteo.com"
const geocodeHost = "geocoding-api.open-meteo.com"
const maxSolarBody = 256 * 1024

type SolarInput struct {
	Enabled   *bool    `json:"enabled"`
	Latitude  *float64 `json:"latitude"`
	Longitude *float64 `json:"longitude"`
}
type ToggleInput struct {
	Enabled *bool `json:"enabled"`
}
type SolarPrefs struct {
	Enabled, Configured bool
	Latitude, Longitude float64
	Label               string
}
type SolarDay struct{ Date, Sunrise, Sunset string }
type SolarCache struct {
	FutureChecked                   bool      `json:"FutureChecked,omitempty"`
	Tomorrow                        *SolarDay `json:"Tomorrow,omitempty"`
	Latitude, Longitude             float64
	Timezone, Date, Sunrise, Sunset string
	LastSuccess                     time.Time
}
type SolarStatus struct {
	Enabled     bool   `json:"enabled"`
	Configured  bool   `json:"configured"`
	Location    string `json:"location"`
	Timezone    string `json:"timezone"`
	Date        string `json:"date"`
	Sunrise     string `json:"sunrise"`
	Sunset      string `json:"sunset"`
	Source      string `json:"source"`
	LastSuccess string `json:"lastSuccess"`
	Reason      string `json:"reason"`
	Busy        bool   `json:"busy"`
}
type SolarCandidate struct {
	Label     string  `json:"label"`
	Latitude  float64 `json:"-"`
	Longitude float64 `json:"-"`
}
type SolarSearchStatus struct {
	Candidates []SolarCandidate `json:"candidates"`
	Busy       bool             `json:"busy"`
	Reason     string           `json:"reason"`
	ID         string           `json:"id"`
}
type SolarController struct {
	mu                                  sync.Mutex
	pref                                SolarPrefs
	cache                               *SolarCache
	zone                                *time.Location
	online, busy                        bool
	reason                              string
	lastAttempt, lastSearch, lastConfig time.Time
	generation, searchGeneration        uint64
	cancel, searchCancel                context.CancelFunc
	savePrefs                           func(SolarPrefs) error
	saveCache                           func(*SolarCache) error
	forecast                            func(context.Context, float64, float64, time.Time) (SolarCache, error)
	geocode                             func(context.Context, string) ([]SolarCandidate, error)
	search                              SolarSearchStatus
}

func quantizedCoordinates(lat, lon float64) bool {
	return !math.IsNaN(lat) && !math.IsNaN(lon) && !math.IsInf(lat, 0) && !math.IsInf(lon, 0) && math.Abs(lat) <= 90 && math.Abs(lon) <= 180 && math.Abs(lat*10-math.Round(lat*10)) < 1e-6 && math.Abs(lon*10-math.Round(lon*10)) < 1e-6
}
func cleanSolarLabel(s string, max int) string {
	s = strings.TrimSpace(strings.Map(func(r rune) rune {
		if unicode.IsControl(r) || r == '\u202e' || r == '\u202d' || (r >= 0x2066 && r <= 0x2069) {
			return -1
		}
		return r
	}, s))
	x := []rune(s)
	if len(x) > max {
		s = string(x[:max])
	}
	return s
}
func validSolarPref(p SolarPrefs) bool {
	if !p.Configured {
		return !p.Enabled
	}
	return quantizedCoordinates(p.Latitude, p.Longitude) && p.Label != "" && p.Label == cleanSolarLabel(p.Label, 100)
}
func solarLocation(p SolarPrefs) string {
	if p.Label != "" {
		return p.Label
	}
	return fmt.Sprintf("纬度 %.1f°，经度 %.1f°", p.Latitude, p.Longitude)
}
func coordinatePref(lat, lon float64) SolarPrefs {
	p := SolarPrefs{Enabled: true, Configured: true, Latitude: lat, Longitude: lon}
	p.Label = solarLocation(p)
	return p
}
func validSolarCache(c SolarCache, p SolarPrefs) (*time.Location, bool) {
	if !p.Configured || c.Latitude != p.Latitude || c.Longitude != p.Longitude || c.LastSuccess.IsZero() || c.Timezone == "" || len(c.Timezone) > 100 || c.Timezone == "Local" {
		return nil, false
	}
	z, e := time.LoadLocation(c.Timezone)
	if e != nil {
		return nil, false
	}
	if _, e = time.Parse("2006-01-02", c.Date); e != nil {
		return nil, false
	}
	r, a := clockMinute(c.Sunrise)
	s, b := clockMinute(c.Sunset)
	return z, a && b && r != s
}
func newSolar() *SolarController { return &SolarController{forecast: fetchSolar, geocode: searchSolar} }
func (s *SolarController) load(p SolarPrefs, c *SolarCache) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if validSolarPref(p) {
		s.pref = p
		if c != nil {
			if z, ok := validSolarCache(*c, p); ok {
				s.cache = c
				s.zone = z
			}
		}
	}
}
func (s *SolarController) todayLocked(now time.Time) bool {
	return s.cache != nil && s.zone != nil && s.cache.Date == now.In(s.zone).Format("2006-01-02")
}

// forecastDayLocked returns only a validated civil date covered by the cached
// forecast. A cached second day must not suppress the normal next-day refresh.
func (s *SolarController) forecastDayLocked(now time.Time) (SolarDay, bool) {
	if s.cache == nil || s.zone == nil {
		return SolarDay{}, false
	}
	c := s.cache
	if s.todayLocked(now) {
		return SolarDay{c.Date, c.Sunrise, c.Sunset}, true
	}
	d := c.Tomorrow
	if d == nil || d.Date != now.In(s.zone).Format("2006-01-02") {
		return SolarDay{}, false
	}
	date, e := time.Parse("2006-01-02", c.Date)
	r, a := clockMinute(d.Sunrise)
	v, b := clockMinute(d.Sunset)
	if e != nil || d.Date != date.AddDate(0, 0, 1).Format("2006-01-02") || !a || !b || r == v {
		return SolarDay{}, false
	}
	return *d, true
}
func (s *SolarController) status(now time.Time, p WarmthProfile) SolarStatus {
	out := SolarStatus{Source: "manual", Sunrise: p.Sunrise, Sunset: p.Sunset, Reason: "本机手动时间"}
	if s == nil {
		return out
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	out.Enabled = s.pref.Enabled
	out.Configured = s.pref.Configured
	out.Busy = s.busy
	if s.pref.Configured {
		out.Location = solarLocation(s.pref)
	}
	if !s.pref.Enabled {
		return out
	}
	if s.cache != nil {
		out.LastSuccess = s.cache.LastSuccess.Format(time.RFC3339)
		out.Timezone = s.cache.Timezone
		if s.zone != nil {
			out.Date = now.In(s.zone).Format("2006-01-02")
		}
	}
	if day, ok := s.forecastDayLocked(now); ok {
		out.Sunrise = day.Sunrise
		out.Sunset = day.Sunset
		out.Date = day.Date
		out.Source = "cache"
		if s.online && s.todayLocked(now) {
			out.Source = "online"
		}
		out.Reason = "Open-Meteo 地区日出日落"
		if s.reason != "" {
			out.Reason = s.reason
		}
		return out
	}
	out.Source = "fallback"
	out.Reason = "地区当日数据不可用；使用手动备用时间"
	if s.reason != "" {
		out.Reason = s.reason + "；使用电脑手动时间"
	} else if s.busy {
		out.Reason = "地区数据同步中；暂用手动备用时间"
	}
	return out
}
func (s *SolarController) schedule(p WarmthProfile, now time.Time) (WarmthProfile, time.Time) {
	if s == nil || p.Mode != "schedule" {
		return p, now
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	day, ok := s.forecastDayLocked(now)
	if !s.pref.Enabled || !ok {
		return p, now
	}
	p.Sunrise = day.Sunrise
	p.Sunset = day.Sunset
	return p, now.In(s.zone)
}
func (s *SolarController) configure(p SolarPrefs, now time.Time) error {
	if s == nil || !validSolarPref(p) {
		return errors.New("无效地区或坐标")
	}
	s.mu.Lock()
	if p == s.pref {
		s.mu.Unlock()
		return nil
	}
	if p.Enabled && !s.lastConfig.IsZero() && now.Sub(s.lastConfig) >= 0 && now.Sub(s.lastConfig) < 3*time.Second {
		s.mu.Unlock()
		return errors.New("地区设置请求过于频繁")
	}
	if s.savePrefs == nil || s.savePrefs(p) != nil {
		s.mu.Unlock()
		return errors.New("无法保存联网日出日落设置")
	}
	changed := p.Configured != s.pref.Configured || p.Latitude != s.pref.Latitude || p.Longitude != s.pref.Longitude
	if s.cancel != nil {
		s.cancel()
	}
	s.cancel = nil
	s.generation++
	s.busy = false
	s.lastAttempt = time.Time{}
	if p.Enabled {
		s.lastConfig = now
	}
	s.pref = p
	s.reason = ""
	s.online = false
	if changed {
		s.cache = nil
		s.zone = nil
	}
	s.mu.Unlock()
	if p.Enabled {
		s.kick(now, false)
	}
	return nil
}
func (s *SolarController) currentPref() SolarPrefs {
	if s == nil {
		return SolarPrefs{}
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.pref
}
func (s *SolarController) kick(now time.Time, force bool) bool {
	if s == nil {
		return false
	}
	s.mu.Lock()
	if !s.pref.Enabled || !s.pref.Configured || s.busy || s.forecast == nil {
		s.mu.Unlock()
		return false
	}
	min := 10 * time.Minute
	if force {
		min = 30 * time.Second
	}
	sameDay := s.zone == nil || s.lastAttempt.In(s.zone).Format("2006-01-02") == now.In(s.zone).Format("2006-01-02")
	if !s.lastAttempt.IsZero() && sameDay && now.Sub(s.lastAttempt) >= 0 && now.Sub(s.lastAttempt) < min {
		s.mu.Unlock()
		return false
	}
	if !force && s.todayLocked(now) && s.cache.FutureChecked {
		s.mu.Unlock()
		return false
	}
	q := s.pref
	gen := s.generation
	fetch := s.forecast
	ctx, cancel := context.WithCancel(context.Background())
	s.cancel = cancel
	s.busy = true
	s.lastAttempt = now
	s.mu.Unlock()
	go func() {
		defer cancel()
		c, e := fetch(ctx, q.Latitude, q.Longitude, now)
		s.mu.Lock()
		defer s.mu.Unlock()
		if gen != s.generation || !s.pref.Enabled {
			return
		}
		s.busy = false
		s.cancel = nil
		s.online = false
		if e != nil {
			s.reason = "Open-Meteo同步失败或该地区今日无日出日落"
			return
		}
		z, ok := validSolarCache(c, q)
		if !ok || c.Date != now.In(z).Format("2006-01-02") {
			s.reason = "未得到地区当天有效日出日落"
			return
		}
		if s.saveCache == nil || s.saveCache(&c) != nil {
			s.reason = "联网成功但缓存保存失败"
			return
		}
		s.cache = &c
		s.zone = z
		s.online = true
		s.reason = ""
	}()
	return true
}
func (s *SolarController) stop() {
	if s == nil {
		return
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.generation++
	s.searchGeneration++
	if s.cancel != nil {
		s.cancel()
	}
	if s.searchCancel != nil {
		s.searchCancel()
	}
	s.busy = false
	s.search.Busy = false
}
func (s *SolarController) searchStatus() SolarSearchStatus {
	if s == nil {
		return SolarSearchStatus{}
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	out := s.search
	out.Candidates = append([]SolarCandidate{}, s.search.Candidates...)
	return out
}
func (s *SolarController) searchCity(q string, now time.Time) error {
	if s == nil {
		return errors.New("地区同步功能不可用")
	}
	q = strings.TrimSpace(q)
	if len([]rune(q)) < 2 || q != cleanSolarLabel(q, 60) {
		return errors.New("城市名称须为 2–60 个字符")
	}
	s.mu.Lock()
	if s.geocode == nil || (!s.lastSearch.IsZero() && now.Sub(s.lastSearch) >= 0 && now.Sub(s.lastSearch) < time.Second) {
		s.mu.Unlock()
		return errors.New("城市查询暂不可用")
	}
	if s.searchCancel != nil {
		s.searchCancel()
	}
	s.searchGeneration++
	gen := s.searchGeneration
	s.lastSearch = now
	s.search = SolarSearchStatus{Busy: true, ID: strconv.FormatUint(gen, 10), Reason: "Open-Meteo 搜索城市"}
	ctx, cancel := context.WithCancel(context.Background())
	s.searchCancel = cancel
	fetch := s.geocode
	s.mu.Unlock()
	go func() {
		defer cancel()
		rows, e := fetch(ctx, q)
		s.mu.Lock()
		defer s.mu.Unlock()
		if gen != s.searchGeneration {
			return
		}
		s.search.Busy = false
		s.searchCancel = nil
		if e != nil {
			s.search.Reason = "城市查询失败；可重新查询"
			return
		}
		s.search.Candidates = rows
		if len(rows) == 0 {
			s.search.Reason = "未找到匹配城市；需补充地区名称"
			return
		}
		s.search.Reason = "选择匹配地区以确认同步"
	}()
	return nil
}
func (s *SolarController) choose(index int, id string, now time.Time) error {
	if s == nil {
		return errors.New("未执行城市查询")
	}
	s.mu.Lock()
	if s.search.ID != id || s.search.Busy || index < 0 || index >= len(s.search.Candidates) {
		s.mu.Unlock()
		return errors.New("未选择当前查询结果")
	}
	c := s.search.Candidates[index]
	s.mu.Unlock()
	p := coordinatePref(c.Latitude, c.Longitude)
	p.Label = c.Label
	return s.configure(p, now)
}

// Hardcoded HTTPS-only endpoint options; never takes a URL or external headers
// from phone or app. No redirect is followed, and reads are strictly bounded.
func solarJSON(ctx context.Context, host, path string, q url.Values, dst any) error {
	if !(host == forecastHost && path == "/v1/forecast") && !(host == geocodeHost && path == "/v1/search") {
		return errors.New("invalid solar endpoint")
	}
	u := url.URL{Scheme: "https", Host: host, Path: path, RawQuery: q.Encode()}
	client := &http.Client{Timeout: 8 * time.Second, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }}
	req, e := http.NewRequestWithContext(ctx, http.MethodGet, u.String(), nil)
	if e != nil {
		return e
	}
	req.Header.Set("Accept", "application/json")
	res, e := client.Do(req)
	if e != nil {
		return e
	}
	defer res.Body.Close()
	if res.StatusCode != 200 {
		return errors.New("solar response not successful")
	}
	b, e := io.ReadAll(io.LimitReader(res.Body, maxSolarBody+1))
	if e != nil || len(b) > maxSolarBody {
		return errors.New("solar response too large")
	}
	if e = json.Unmarshal(b, dst); e != nil {
		return e
	}
	return nil
}

type forecastResponse struct {
	Timezone string `json:"timezone"`
	Daily    struct {
		Time    []string  `json:"time"`
		Sunrise []*string `json:"sunrise"`
		Sunset  []*string `json:"sunset"`
	} `json:"daily"`
}

func parseForecast(r forecastResponse, lat, lon float64, now time.Time) (SolarCache, error) {
	var c SolarCache
	if !quantizedCoordinates(lat, lon) || r.Timezone == "" || len(r.Timezone) > 100 || r.Timezone == "Local" {
		return c, errors.New("invalid region")
	}
	z, e := time.LoadLocation(r.Timezone)
	if e != nil {
		return c, e
	}
	date := now.In(z).Format("2006-01-02")
	count := len(r.Daily.Time)
	if count < 1 || count > 2 || len(r.Daily.Sunrise) != count || len(r.Daily.Sunset) != count || r.Daily.Time[0] != date {
		return c, errors.New("missing today's sunrise or sunset")
	}
	parseDay := func(i int, expected string) (SolarDay, bool) {
		if r.Daily.Time[i] != expected || r.Daily.Sunrise[i] == nil || r.Daily.Sunset[i] == nil {
			return SolarDay{}, false
		}
		read := func(v string) (string, bool) {
			if len(v) != 16 || !strings.HasPrefix(v, expected+"T") {
				return "", false
			}
			_, ok := clockMinute(v[11:])
			return v[11:], ok
		}
		rise, a := read(*r.Daily.Sunrise[i])
		set, b := read(*r.Daily.Sunset[i])
		return SolarDay{expected, rise, set}, a && b && rise != set
	}
	today, ok := parseDay(0, date)
	if !ok {
		return c, errors.New("invalid or polar day solar times")
	}
	c = SolarCache{FutureChecked: true, Latitude: lat, Longitude: lon, Timezone: r.Timezone, Date: date, Sunrise: today.Sunrise, Sunset: today.Sunset, LastSuccess: now}
	if count == 2 {
		if next, ok := parseDay(1, now.In(z).AddDate(0, 0, 1).Format("2006-01-02")); ok {
			c.Tomorrow = &next
		}
	}
	return c, nil
}
func fetchSolar(ctx context.Context, lat, lon float64, now time.Time) (SolarCache, error) {
	var r forecastResponse
	if !quantizedCoordinates(lat, lon) {
		return SolarCache{}, errors.New("invalid coordinates")
	}
	q := url.Values{"latitude": {fmt.Sprintf("%.1f", lat)}, "longitude": {fmt.Sprintf("%.1f", lon)}, "daily": {"sunrise,sunset"}, "timezone": {"auto"}, "forecast_days": {"2"}}
	if e := solarJSON(ctx, forecastHost, "/v1/forecast", q, &r); e != nil {
		return SolarCache{}, e
	}
	return parseForecast(r, lat, lon, now)
}

type geocodeResponse struct {
	Results []struct {
		Name      string   `json:"name"`
		Admin     string   `json:"admin1"`
		Country   string   `json:"country"`
		Latitude  *float64 `json:"latitude"`
		Longitude *float64 `json:"longitude"`
	} `json:"results"`
}

func searchSolar(ctx context.Context, name string) ([]SolarCandidate, error) {
	if len([]rune(name)) < 2 || name != cleanSolarLabel(name, 60) {
		return nil, errors.New("invalid city name")
	}
	var r geocodeResponse
	if e := solarJSON(ctx, geocodeHost, "/v1/search", url.Values{"name": {name}, "count": {"8"}, "language": {"zh"}, "format": {"json"}}, &r); e != nil {
		return nil, e
	}
	out := []SolarCandidate{}
	for _, x := range r.Results {
		if x.Latitude == nil || x.Longitude == nil || cleanSolarLabel(x.Name, 60) == "" {
			continue
		}
		lat, lon := math.Round(*x.Latitude*10)/10, math.Round(*x.Longitude*10)/10
		if !quantizedCoordinates(lat, lon) {
			continue
		}
		parts := []string{cleanSolarLabel(x.Name, 60)}
		for _, v := range []string{x.Admin, x.Country} {
			if a := cleanSolarLabel(v, 30); a != "" && a != parts[0] {
				parts = append(parts, a)
			}
		}
		out = append(out, SolarCandidate{cleanSolarLabel(strings.Join(parts, " · "), 100), lat, lon})
		if len(out) == 8 {
			break
		}
	}
	return out, nil
}

// Hold deadlines may use a validated next-day result without treating a
// historical time as current or changing the existing warmth refresh policy.
func (s *SolarController) holdNextEvent(now time.Time, kind string) (time.Time, bool) {
	if s == nil {
		return time.Time{}, false
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	if !s.pref.Enabled || s.cache == nil || s.zone == nil {
		return time.Time{}, false
	}
	if _, ok := validSolarCache(*s.cache, s.pref); !ok {
		return time.Time{}, false
	}
	days := []SolarDay{{s.cache.Date, s.cache.Sunrise, s.cache.Sunset}}
	if d := s.cache.Tomorrow; d != nil {
		base, e := time.Parse("2006-01-02", s.cache.Date)
		r, rok := clockMinute(d.Sunrise)
		v, vok := clockMinute(d.Sunset)
		if e == nil && d.Date == base.AddDate(0, 0, 1).Format("2006-01-02") && rok && vok && r != v {
			days = append(days, *d)
		}
	}
	for _, d := range days {
		for _, offset := range []int{0, 1} {
			date := now.In(s.zone).AddDate(0, 0, offset)
			if date.Format("2006-01-02") != d.Date {
				continue
			}
			hm := d.Sunrise
			if kind == "sunset" {
				hm = d.Sunset
			}
			if t, ok := civilEvent(now, s.zone, date, hm); ok {
				return t, true
			}
		}
	}
	return time.Time{}, false
}
