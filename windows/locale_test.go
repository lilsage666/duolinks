package main
import ("testing";"strings")
func TestUILanguageLocaleMapping(t *testing.T){
 for _,x:=range []struct{id uint16;want string}{{0x0804,"zh-CN"},{0x0404,"zh-CN"},{0x0c04,"zh-CN"},{0x0409,"en"},{0x0411,"en"},{0x040c,"en"}}{
 if got:=systemUILocale(x.id);got!=x.want{t.Fatalf("%x: %s, want %s",x.id,got,x.want)}}
 for _,p:=range []string{"en","zh-CN","system"}{if !validUILanguage(p){t.Fatal(p)}}
 for _,p:=range []string{"","auto","ja","EN","en-US","<script>"}{if validUILanguage(p){t.Fatal(p)}}
 if resolvedUILocale("system","zh-CN")!="zh-CN"||resolvedUILocale("system","en")!="en"||resolvedUILocale("en","zh-CN")!="en"||resolvedUILocale("zh-CN","en")!="zh-CN"{t.Fatal("language override")}
}
func TestUIStrings(t *testing.T){if len(nativeCatalog)<890{t.Fatal("catalog incomplete")};for _,p:=range []string{"光照","工作台","统计","设置","界面语言","跟随系统","取消并恢复","显示主窗口","退出 duolinks"}{if localizedText("en",p)==p||strings.TrimSpace(localizedText("en",p))==""{t.Fatal(p)};if localizedText("zh-CN",p)!=p{t.Fatal(p)}}}
