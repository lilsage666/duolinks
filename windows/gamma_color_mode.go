package main

import "errors"

// Microsoft Windows SDK wingdi.h:
// DISPLAYCONFIG_ADVANCED_COLOR_MODE_SDR=0, WCG=1, HDR=2;
// modern flags: active bit 1, HDR user enabled bit 5, WCG user enabled bit 7.
// Reserved/capability bits do not imply an enabled advanced-color mode.
func gammaSDRModern(mode, flags, encoding, bits uint32) error {
	if mode != 0 || flags&((1<<1)|(1<<5)|(1<<7)) != 0 {
		return errors.New("HDR 或广色域正在启用；暖光未修改，建议使用 Windows 夜间模式")
	}
	if encoding != 0 || bits < 8 || bits > 16 {
		return errors.New("无法确认 SDR RGB 色彩模式")
	}
	return nil
}
func gammaSDRLegacy(flags, encoding, bits uint32) error {
	if flags&6 != 0 {
		return errors.New("旧 Windows 接口无法确认高级颜色已关闭；建议使用 Windows 夜间模式")
	}
	if encoding != 0 || bits < 8 || bits > 16 {
		return errors.New("无法确认 SDR RGB 色彩模式")
	}
	return nil
}
