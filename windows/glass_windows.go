//go:build windows && amd64

package main

import (
	"fmt"
	"syscall"
	"unsafe"
)

type rect struct{ L, T, R, B int32 }
type paintStruct struct {
	DC                 uintptr
	Erase              int32
	Box                rect
	Restore, IncUpdate int32
	Reserved           [32]byte
}
type drawItem struct {
	CtlType, CtlID, ItemID, ItemAction, ItemState uint32
	_                                             uint32
	HW, DC                                        uintptr
	Box                                           rect
	Data                                          uintptr
}

var bgCol = color(255, 255, 255)
var cardCol = color(250, 250, 250)
var fieldCol = color(255, 255, 255)
var glassCol = color(236, 236, 236)
var borderCol = color(211, 211, 211)
var topCol = color(255, 255, 255)
var textCol = color(25, 25, 25)
var mutedCol = color(82, 82, 82)
var mintCol = color(224, 224, 224)
var darkText = color(24, 24, 24)
var focusCol = color(92, 92, 92)
var stopCol = color(159, 45, 59)
var bgB, cardB, fieldB uintptr
var isSettings bool
var toggleState = map[int]bool{12: true, 32: false}
var dashboardIDs = []int{1, 4, 10, 12, 20, 22, 23, 25, 26, 28, 29, 32, 34, 36, 37, 39, 40}
var settingIDs = []int{2, 3, 5, 6, 7, 8, 9, 13, 14, 15, 16, 17, 18, 24, 31, 33, 43, 44, 45, 46, 47}
var headIDs = map[int]bool{80: true, 81: true, 90: true, 30: true}

func brush(col uintptr) uintptr { b, _, _ := g32.NewProc("CreateSolidBrush").Call(col); return b }
func del(h uintptr) {
	if h != 0 {
		g32.NewProc("DeleteObject").Call(h)
	}
}
func invalidate(h uintptr) { u32.NewProc("InvalidateRect").Call(h, 0, 1) }
func boxRect(x, y, w, h int) rect {
	return rect{int32(scale(x)), int32(scale(y)), int32(scale(x + w)), int32(scale(y + h))}
}
func fill(dc uintptr, r rect, col uintptr) {
	b := brush(col)
	u32.NewProc("FillRect").Call(dc, uintptr(unsafe.Pointer(&r)), b)
	del(b)
}
func rounded(dc uintptr, r rect, radius int, fillC, stroke uintptr) {
	b := brush(fillC)
	p, _, _ := g32.NewProc("CreatePen").Call(0, 1, stroke)
	sel := g32.NewProc("SelectObject")
	oldB, _, _ := sel.Call(dc, b)
	oldP, _, _ := sel.Call(dc, p)
	g32.NewProc("RoundRect").Call(dc, uintptr(r.L), uintptr(r.T), uintptr(r.R), uintptr(r.B), scale(radius), scale(radius))
	sel.Call(dc, oldP)
	sel.Call(dc, oldB)
	del(p)
	del(b)
}
func line(dc uintptr, x, y, x2, y2 int32, col uintptr) {
	p, _, _ := g32.NewProc("CreatePen").Call(0, 1, col)
	o, _, _ := g32.NewProc("SelectObject").Call(dc, p)
	g32.NewProc("MoveToEx").Call(dc, uintptr(x), uintptr(y), 0)
	g32.NewProc("LineTo").Call(dc, uintptr(x2), uintptr(y2))
	g32.NewProc("SelectObject").Call(dc, o)
	del(p)
}
func drawCard(dc uintptr, x, y, w, h int) {
	rounded(dc, boxRect(x+1, y+5, w-2, h), 22, color(233, 233, 233), color(233, 233, 233))
	r := boxRect(x, y, w, h)
	rounded(dc, r, 22, cardCol, borderCol)
	line(dc, r.L+int32(scale(17)), r.T+1, r.R-int32(scale(17)), r.T+1, topCol)
}
func drawBackground(h uintptr) {
	var ps paintStruct
	dc, _, _ := u32.NewProc("BeginPaint").Call(h, uintptr(unsafe.Pointer(&ps)))
	if dc == 0 {
		return
	}
	defer u32.NewProc("EndPaint").Call(h, uintptr(unsafe.Pointer(&ps)))
	var r rect
	u32.NewProc("GetClientRect").Call(h, uintptr(unsafe.Pointer(&r)))
	mem, _, _ := g32.NewProc("CreateCompatibleDC").Call(dc)
	if mem == 0 {
		return
	}
	defer g32.NewProc("DeleteDC").Call(mem)
	bmp, _, _ := g32.NewProc("CreateCompatibleBitmap").Call(dc, uintptr(r.R), uintptr(r.B))
	if bmp == 0 {
		return
	}
	defer del(bmp)
	sel := g32.NewProc("SelectObject")
	old, _, _ := sel.Call(mem, bmp)
	defer sel.Call(mem, old)
	fill(mem, r, bgCol)
	// Layered gradients in the window background only, with opaque high-contrast content.
	for i := 0; i < 55; i++ {
		t := i * 100 / 54
		y := int32(scale(84)) + int32(i)*(r.B-int32(scale(84)))/55
		yn := int32(scale(84)) + int32(i+1)*(r.B-int32(scale(84)))/55
		c := color(uintptr(255-3*t/100), uintptr(255-3*t/100), uintptr(255-3*t/100))
		fill(mem, rect{0, y, r.R, yn + 1}, c)
	}
	if isSettings {
		drawCard(mem, 24, 88, 376, 234)
		drawCard(mem, 416, 88, 376, 234)
		drawCard(mem, 24, 340, 768, 146)
	} else {
		drawCard(mem, 24, 88, 376, 206)
		drawCard(mem, 416, 88, 376, 206)
		drawCard(mem, 24, 312, 376, 184)
		drawCard(mem, 416, 312, 376, 184)
	}
	// Page footer is solid for crisp labels and easy readability.
	fill(mem, rect{0, int32(scale(510)), r.R, r.B}, bgCol)
	u32.NewProc("DrawIconEx").Call(mem, scale(25), scale(17), icon, scale(48), scale(48), 0, 0, 3)
	g32.NewProc("BitBlt").Call(dc, 0, 0, uintptr(r.R), uintptr(r.B), mem, 0, 0, 0x00CC0020)
}
func idOf(h uintptr) int {
	for id, v := range controls {
		if h == v {
			return id
		}
	}
	return -1
}
func controlColor(dc, h uintptr, msg uint32) uintptr {
	id := idOf(h)
	col := textCol
	bg := cardCol
	b := cardB
	if headIDs[id] {
		bg = bgCol
		b = bgB
	}
	switch id {
	case 23, 26, 29, 34, 39, 40, 41, 42, 9, 24, 44, 46, 47, 49, 50, 51, 81, 30:
		col = mutedCol
	case 36, 37:
		col = color(32, 32, 32)
	}
	if id == 13 || id == 14 || id == 5 || msg == 0x133 || msg == 0x134 {
		bg = fieldCol
		b = fieldB
	}
	g32.NewProc("SetTextColor").Call(dc, col)
	g32.NewProc("SetBkColor").Call(dc, bg)
	return b
}
func ownerDraw(l uintptr) uintptr {
	d := (*drawItem)(unsafe.Pointer(l))
	id := int(d.CtlID)
	if id == 0 {
		return 0
	}
	bg := cardCol
	if id == 90 {
		bg = bgCol
	}
	fill(d.DC, d.Box, bg)
	// The action surface is layered glass: dark translucent appearance, light top rim.
	r := d.Box
	r.L += 1
	r.T += 1
	r.R -= 1
	r.B -= 2
	base, outline, fg := glassCol, borderCol, textCol
	text := textOf(controls[id])
	if id == 4 || id == 22 || id == 15 {
		base = mintCol
		outline = color(190, 190, 190)
		fg = darkText
	}
	if (id == 4 && server != nil) || (id == 22 && text == "关闭遥控") {
		base = color(237, 237, 237)
		outline = color(205, 205, 205)
		fg = stopCol
	}
	if id == 12 || id == 32 {
		if checked(id) {
			base = mintCol
			outline = color(195, 195, 195)
			fg = darkText
			text = text + "  ·  开"
		} else {
			text = text + "  ·  关"
		}
	}
	if d.ItemState&4 != 0 {
		base = color(244, 244, 244)
		outline = color(223, 223, 223)
		fg = color(116, 116, 116)
	}
	if d.ItemState&1 != 0 {
		if base == mintCol {
			base = color(210, 210, 210)
		} else {
			base = color(222, 222, 222)
		}
	}
	if d.ItemState&16 != 0 {
		outline = focusCol
	}
	rounded(d.DC, r, 40, base, outline)
	if d.ItemState&4 == 0 {
		// Clip subtle specular gradient to rounded button shape.
		rg, _, _ := g32.NewProc("CreateRoundRectRgn").Call(uintptr(r.L+2), uintptr(r.T+2), uintptr(r.R-1), uintptr(r.B-1), scale(37), scale(37))
		if rg != 0 {
			g32.NewProc("SelectClipRgn").Call(d.DC, rg)
			height := r.B - r.T
			for i := 0; i < 13; i++ {
				k := uint32(32 - i*2)
				if i > 8 {
					k = uint32(16 + (i-8)*2)
				}
				mix := func(v uintptr) uintptr { return (v*uintptr(100-k) + 255*uintptr(k)) / 100 }
				cc := color(mix(base&255), mix((base>>8)&255), mix((base>>16)&255))
				y := r.T + int32(i)*height/13
				yn := r.T + int32(i+1)*height/13
				fill(d.DC, rect{r.L, y, r.R, yn + 1}, cc)
			}
			g32.NewProc("SelectClipRgn").Call(d.DC, 0)
			del(rg)
		}
	}
	if d.ItemState&4 == 0 {
		// Bright upper reflection and subtle lower refraction, only on controls.
		inner := r
		inner.L += int32(scale(3))
		inner.R -= int32(scale(3))
		inner.T += int32(scale(3))
		inner.B -= int32(scale(3))
		line(d.DC, inner.L+int32(scale(13)), inner.T, inner.R-int32(scale(13)), inner.T, topCol)
		line(d.DC, inner.L+int32(scale(17)), inner.B-1, inner.R-int32(scale(17)), inner.B-1, color(211, 211, 211))
	}
	g32.NewProc("SetBkMode").Call(d.DC, 1)
	g32.NewProc("SetTextColor").Call(d.DC, fg)
	sel := g32.NewProc("SelectObject")
	o, _, _ := sel.Call(d.DC, normal)
	g32.NewProc("SetTextAlign").Call(d.DC, 0)
	textU, _ := syscall.UTF16FromString(text)
	u32.NewProc("DrawTextW").Call(d.DC, uintptr(unsafe.Pointer(&textU[0])), ^uintptr(0), uintptr(unsafe.Pointer(&r)), 0x25|0x8000)
	sel.Call(d.DC, o)
	return 1
}
func settingsPage(on bool) {
	isSettings = on
	for _, id := range dashboardIDs {
		v := uintptr(5)
		if on {
			v = 0
		}
		show.Call(controls[id], v)
	}
	for _, id := range settingIDs {
		v := uintptr(0)
		if on {
			v = 5
		}
		show.Call(controls[id], v)
	}
	if on {
		value(90, "返回首页")
		value(81, "设置")
	} else {
		value(90, "设置")
		value(81, "")
	}
	invalidate(hwnd)
	refresh()
}
func selectedLaunchLabel() string {
	app.mu.Lock()
	defer app.mu.Unlock()
	for _, a := range app.actions {
		if a.Kind == "launch" {
			return a.Label
		}
	}
	return "尚未选择启动程序"
}
func makeV3UI() {
	bgB = brush(bgCol)
	cardB = brush(cardCol)
	fieldB = brush(fieldCol)
	label(80, "duolinks", 86, 18, 320, 45, big)
	label(81, "本地控制中心", 86, 52, 260, 26, small)
	button(90, "设置", 655, 20, 137, 46)
	// Dashboard: high-frequency, direct controls.
	label(1, "手机连接", 44, 105, 335, 30, bold)
	label(26, "未启动", 44, 146, 335, 40, normal)
	label(39, "未连接", 44, 187, 335, 30, small)
	button(4, "启动服务", 44, 237, 336, 44)
	label(20, "工作窗口", 436, 105, 335, 30, bold)
	label(23, "未绑定", 436, 146, 335, 42, normal)
	label(40, "语音输入不自动发送", 436, 192, 335, 30, small)
	button(22, "绑定编辑器（4 秒）", 436, 237, 336, 44)
	live(22, false)
	label(10, "自动调光", 44, 328, 335, 30, bold)
	label(36, "— lx", 44, 372, 155, 32, big)
	label(37, "等待手机", 208, 373, 170, 32, normal)
	button(12, "跟随环境光", 44, 438, 336, 44)
	check(12, true)
	label(25, "语音与快捷动作", 436, 328, 335, 30, bold)
	label(29, "本地语音 · 就绪", 436, 367, 335, 30, normal)
	label(34, "快捷动作："+selectedLaunchLabel(), 436, 400, 335, 30, small)
	button(28, "语音检测", 436, 438, 158, 44)
	button(32, "快捷动作", 606, 438, 166, 44)
	check(32, false)
	// Reserved IDs to keep page visibility logic simple.
	// Pairing, display settings, permissions and launch action live in a second page.
	label(43, "连接与配对", 44, 104, 335, 30, bold)
	label(44, "局域网地址", 44, 146, 335, 25, small)
	child(2, "COMBOBOX", "", 0x10203, 0, 44, 175, 260, 180, normal)
	button(3, "刷新", 312, 170, 68, 44)
	label(8, "配对令牌", 44, 225, 335, 25, small)
	edit(5, app.token, 44, 252, 336, 29, true, mono)
	button(6, "复制", 44, 286, 153, 30)
	button(7, "更换令牌", 205, 286, 175, 30)
	label(45, "显示与语音", 436, 104, 335, 30, bold)
	label(16, "自动亮度范围", 436, 149, 335, 30, small)
	edit(13, fmt.Sprintf("%d", app.min), 436, 185, 84, 32, false, normal)
	label(17, "至", 535, 189, 30, 26, normal)
	edit(14, fmt.Sprintf("%d", app.max), 575, 185, 84, 32, false, normal)
	label(18, "%", 668, 189, 30, 26, normal)
	button(15, "保存范围", 436, 229, 336, 44)
	label(46, "关闭自动调光不会影响语音与遥控。", 436, 285, 335, 33, small)
	label(47, "安全与快捷动作", 44, 354, 335, 30, bold)
	label(9, "仅在可信私人 Wi-Fi 使用；配对令牌长期有效，局域网传输不加密。", 44, 391, 728, 28, small)
	label(24, "只有明确绑定的前台窗口可接收文字或按键。手机不能执行任意命令。", 44, 422, 728, 28, small)
	button(33, "选择启动程序", 604, 452, 168, 34)
	label(31, "手机摇一摇可执行你选定的本机软件或固定动作。", 44, 456, 548, 28, small)
	label(30, "", 26, 523, 766, 52, small)
	settingsPage(false)
}
