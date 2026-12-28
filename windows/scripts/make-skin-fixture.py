# Run from a scratch output directory. This builds an offline, anonymous HTML fixture.
import base64, re
from pathlib import Path
root=Path(__file__).resolve().parents[1]
s=(root/'interface.html').read_text('utf8')
go=(root/'web_windows.go').read_text('utf8')
files={v:k for k,v in re.findall(r'//go:embed ([^\n]+)\nvar (\w+) \[\]byte',go)}
files.update(ambientMoonThumb='ambient/ambient-moonline-thumb.jpg',ambientPrismThumb='ambient/ambient-prism-thumb.jpg',ambientDuskThumb='ambient/ambient-dusk-thumb.jpg')
for a,b in {'__LOCALE_UI__':'locale_ui.js','__LAMP_SCRIPT__':'duolinks-lamp.js','__OPTICAL_SCRIPT__':'optical-v29.js','__EN_CATALOG__':'locales/en.json'}.items():s=s.replace(a,(root/b).read_text('utf8'))
for key,var in re.findall(r'html = strings.ReplaceAll\(html, "(__\w+__)", base64.StdEncoding.EncodeToString\((\w+)\)\)',go):
 if var in files:s=s.replace(key,base64.b64encode((root/files[var]).read_bytes()).decode())
for key,val in {'__UI_TOKEN__':'fixture','__SCRIPT_NONCE__':'fixture0914','__ENTRANCE_ENABLED__':'false','__ENTRANCE_OVERRIDE__':'false','__SELECTOR_MATERIAL_CLASS0912__':'selector-glass-force','__LOCALE_PREF__':'system','__SYSTEM_LOCALE__':'zh-CN','__SKIN0914__':'original'}.items():s=s.replace(key,val)
assert not re.search(r'__(LAMP|LOCALE|UI|SCRIPT|SKIN|AMBIENT|SFX)_',s)
Path('fixture.html').write_text(s,encoding='utf8')
