//go:build windows && amd64 && qareadonly

package main

import (
	"encoding/base64"
	"encoding/json"
	"github.com/jchv/go-webview2/pkg/edge"
	"os"
	"path/filepath"
	"runtime"
	"syscall"
	"testing"
	"time"
	"unsafe"
)

func TestNativeWebDocumentRelease0910(t *testing.T) {
	if os.Getenv("DUOLINKS_READONLY_WEBVIEW_QA") != "1" {
		t.Skip("isolated native UI only")
	}
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	uiSession, _ = newToken()
	scriptNonce, _ = newToken()
	html := renderEmbeddedDocument0921()
	if n := len("data:text/html;base64,") + base64.StdEncoding.EncodedLen(len(html)); n <= 2097152 {
		t.Fatalf("fixture no longer reproduces oversized URL: %d", n)
	} else {
		t.Logf("old URL bytes=%d, raw HTML bytes=%d", n, len(html))
	}
	i, _, _ := k32.NewProc("GetModuleHandleW").Call(0)
	name := u("DuoIsolatedWebViewRelease0910")
	proc := syscall.NewCallback(func(h uintptr, m uint32, w, l uintptr) uintptr { r, _, _ := def.Call(h, uintptr(m), w, l); return r })
	c := wc{Proc: proc, Inst: i, Name: name}
	c.Size = uint32(unsafe.Sizeof(c))
	r, _, _ := u32.NewProc("RegisterClassExW").Call(uintptr(unsafe.Pointer(&c)))
	if r == 0 {
		t.Fatal("register isolated window")
	}
	h, _, _ := create.Call(0, ptr(name), ptr(u("duolinks - isolated startup QA")), 0x02cf0000, 0, 0, 936, 724, 0, 0, i, 0)
	if h == 0 {
		t.Fatal("create isolated window")
	}
	defer dest.Call(h)
	cr := edge.NewChromium()
	// Caller supplies a unique nonexistent temporary directory and removes it
	// after this process exits; WebView child processes may hold profile files
	// beyond Go's t.TempDir cleanup point.
	base := os.Getenv("DUOLINKS_WEBVIEW_QA_PROFILE")
	if !filepath.IsAbs(base) || os.Mkdir(base, 0700) != nil {
		t.Fatal("fresh isolated profile directory required")
	}
	cr.DataPath = filepath.Join(base, "WebViewQA")
	cr.SetGlobalPermission(edge.CoreWebView2PermissionStateDeny)
	var ready, proof bool
	var emptySave, unexpectedActions int
	var detail string
	cr.MessageCallback = func(raw string) {
		var m struct {
			Token, Action string
			Pass          bool
			Detail        string
			IDs           []string `json:"ids"`
		}
		if json.Unmarshal([]byte(raw), &m) != nil || m.Token != uiSession {
			return
		}
		if m.Action == "saveSystemTiles" && m.IDs != nil && len(m.IDs) == 0 {
			emptySave++
		}
		if m.Action == "workbenchRun" || m.Action == "removeLaunch" || m.Action == "moveLaunch" {
			unexpectedActions++
		}
		if m.Action == "ready" {
			ready = true
		}
		if m.Action == "isolated-proof" {
			proof = m.Pass
			t.Logf("native UI fixture metrics: %s", m.Detail)
			if !m.Pass {
				detail = m.Detail
				if detail == "" {
					detail = "page or lamp missing"
				}
			}
		}
	}
	// A separate transient native window with no app/service/config/hardware path.
	show.Call(h, 1)
	if !cr.Embed(h) {
		t.Fatal("native Embed failed")
	}
	if err := navigateEmbeddedDocument0921(cr, html, func(s string) { detail = s }); err != nil {
		t.Fatal(err)
	}
	start := time.Now()
	u32.NewProc("SetTimer").Call(h, 33, 100, 0)
	defer u32.NewProc("KillTimer").Call(h, 33)
	var message msg
	checked := false
	for time.Since(start) < 35*time.Second && !proof && detail == "" {
		ret, _, _ := u32.NewProc("GetMessageW").Call(uintptr(unsafe.Pointer(&message)), 0, 0, 0)
		if int32(ret) <= 0 {
			break
		}
		u32.NewProc("TranslateMessage").Call(uintptr(unsafe.Pointer(&message)))
		u32.NewProc("DispatchMessageW").Call(uintptr(unsafe.Pointer(&message)))
		if ready && !checked && time.Since(start) > 2*time.Second {
			checked = true
			token, _ := json.Marshal(uiSession)
			cr.Eval(`(()=>{const q=s=>document.querySelector(s),checks={};
            checks.brand=!!q("h1.brand");checks.skinControls=document.querySelectorAll('[data-theme-choice]').length===6;
            for(const id of ["porcelain","lunar","forest","midnight","obsidian","original"]){paintSkin0914(id);checks["skin-"+id]=document.documentElement.dataset.theme===id&&q('[data-theme-choice="'+id+'"]').getAttribute("aria-pressed")==="true"&&typeof DuoLamp.setSkin==="function"&&q("#skin-story0914").textContent.length>3}
            checks.publicVersion=document.body.textContent.includes("v0.91.6")&&!document.body.textContent.includes("v0.92.5");checks.controls=q("#controls-pane").getBoundingClientRect().width>0;checks.canvas=!!q("#lamp-model canvas");checks.renderer=typeof window.renderDeskLink==="function";checks.connectAnchor=!!q("#connect-short91").closest(".connection-line")&&document.querySelectorAll("#connect-short91").length===1;
            q("#connect-short91").click();checks.connectJump=!q("#settings-pane").hidden&&!q("#setting-connection").hidden;
            checks.settingsOrder=[...document.querySelectorAll(".settings-tab")].map(e=>e.dataset.setting).join(",")==="connection,display,workbench,appearance,presence,feedback,diagnostics,about";
            q('[data-setting="appearance"]').click();checks.appearance=!q("#setting-appearance").hidden&&q("#setting-feedback").hidden&&q("#setting-appearance [data-theme-choice]")&&q("#setting-appearance #selector-material0912")!==null;
            q('[data-setting="feedback"]').click();checks.feedback=!q("#setting-feedback").hidden&&q("#setting-appearance").hidden&&q("#setting-feedback [role=switch]")!==null&&q("#setting-feedback [data-theme-choice]")===null;
            q('[data-setting="connection"]').click();
            q('[data-show="controls"]').click();for(let p of ["workbench","stats","settings"]){q('[data-show="'+p+'"]').click();checks[p]=!q("#"+p+"-pane").hidden}
            q('[data-setting="diagnostics"]').click();checks.diagnostic=!q("#setting-diagnostics").hidden&&!!q("#diagnostics-check92");
            q('[data-setting="connection"]').click();const a={id:"fixtureA",name:"Phone A",online:true,primary:true,grants:{brightness:true,stats:false,remote:false,actions:false,launch:false,system:true,catalog:false}},b={id:"fixtureB",name:"Phone B",online:true,grants:{brightness:false,stats:true,remote:true,actions:true,launch:true,system:false,catalog:true}};state={online:true,stats:{enabled:true},devicesV91:{primaryId:a.id,devices:[a,b],secureAvailable:true},cal:{}};renderHome91(state);let cards=[...document.querySelectorAll("#devices-list91 details[data-device]")];cards.forEach(c=>{c.open=true;let advanced=c.querySelector(".advanced-grants91");if(advanced)advanced.open=true});
            setTimeout(()=>{let switches=[...q("#devices-list91").querySelectorAll("input[data-grant]")];let track=switches[0]?.getBoundingClientRect(),row=switches[0]?.closest("label").getBoundingClientRect();checks.count=cards.length===2&&switches.length===14;checks.size=Math.abs(track?.width-54)<=0.5&&Math.abs(track?.height-30)<=0.5&&row?.height>=44-0.5;checks.role=switches.every(e=>e.getAttribute("role")==="switch");checks.independent=cards[0]?.querySelector('[data-grant="brightness"]').checked&&!cards[1]?.querySelector('[data-grant="brightness"]').checked;checks.dependency=cards[0]?.querySelector('[data-grant="actions"]').disabled&&!cards[1]?.querySelector('[data-grant="actions"]').disabled&&cards[0]?.querySelector('[data-grant="catalog"]').disabled&&!cards[1]?.querySelector('[data-grant="catalog"]').disabled;
            state.online=false;renderHome91(state);checks.offline=[...q("#devices-list91").querySelectorAll("input[data-grant]")].every(e=>e.disabled);
            const healthy={online:true,Min:20,Max:100,light:{actual:75,manualSupported:true,manualEnabled:false,autoEnabled:true,mode:"WMI · 1 台"},cal:{}};renderBrightness(healthy);checks.localIndependent=!q("#brightness-slider").disabled;
            const fault={...healthy,light:{...healthy.light,manualSupported:false,mode:"等待背光读回确认；仍未确认时请检查兼容性后重启服务"}};renderBrightness(fault);checks.paused=q("#brightness-slider").disabled&&q("#slider-mode").textContent===statusUI(fault.light.mode);renderBrightness(healthy);checks.readbackRecovered=!q("#brightness-slider").disabled;renderBrightness({...healthy,cal:{active:true}});checks.calibrationGuard=q("#brightness-slider").disabled;
            // Isolated fixture: native select semantics and the existing custom menu routing.
            const selectors=[...document.querySelectorAll("select:not([size]):not([multiple])")];const baseSelect=CSS.supports("appearance:base-select")&&CSS.supports("selector(select::picker(select))");
            const forced=matchMedia("(forced-colors: active)").matches,reduceTransparency=matchMedia("(prefers-reduced-transparency: reduce)").matches,canBlur=CSS.supports("backdrop-filter:blur(1px)");
            const glass=(style)=>forced||reduceTransparency||!canBlur?(style.backdropFilter==="none"||!canBlur)&&!style.backgroundColor.includes("rgba("):style.backdropFilter.includes("blur(")&&style.backgroundColor.includes("rgba(");
            const defaultGlass=(x)=>forced||!canBlur?(!x.backgroundColor.includes("rgba(")&&(x.backdropFilter==="none"||!canBlur)):x.backgroundColor.includes("rgba(")&&x.backdropFilter.includes("blur(");checks.selectorDefault=document.documentElement.classList.contains("selector-glass-force")&&q("#selector-material0912").value==="glass"&&(!baseSelect||forced||selectors.every(e=>defaultGlass(getComputedStyle(e,"::picker(select)"))))&&[...document.querySelectorAll(".menu91,.hold-dialog,.app-picker")].every(e=>defaultGlass(getComputedStyle(e)));renderSelectorMaterial0912({selectorMaterial:"system"});
            const pickers=selectors.map(e=>{let x=getComputedStyle(e,"::picker(select)");return {id:e.id,a:x.appearance,bg:x.backgroundColor,blur:x.backdropFilter}});const menus=[...document.querySelectorAll(".menu91,.hold-dialog,.app-picker")].map(e=>{let x=getComputedStyle(e);return {id:e.id,bg:x.backgroundColor,blur:x.backdropFilter}});
            checks.selectInventory=selectors.length>=12&&selectors.every(e=>e instanceof HTMLSelectElement);checks.selectNative=selectors.every(e=>getComputedStyle(e).appearance===(baseSelect&&!forced?"base-select":"auto"));
            checks.pickerGlass=!baseSelect||forced||selectors.every(e=>glass(getComputedStyle(e,"::picker(select)")));renderSelectorMaterial0912({selectorMaterial:"glass"});const overrideGlass=(x)=>forced||!canBlur?(!x.backgroundColor.includes("rgba(")&&(x.backdropFilter==="none"||!canBlur)):x.backgroundColor.includes("rgba(")&&x.backdropFilter.includes("blur(");checks.selectorOverride=document.documentElement.classList.contains("selector-glass-force")&&q("#selector-material0912").value==="glass"&&(!baseSelect||forced||selectors.every(e=>overrideGlass(getComputedStyle(e,"::picker(select)"))))&&[...document.querySelectorAll(".menu91,.hold-dialog,.app-picker")].every(e=>overrideGlass(getComputedStyle(e)));renderSelectorMaterial0912({selectorMaterial:"system"});checks.selectorReset=!document.documentElement.classList.contains("selector-glass-force")&&q("#selector-material0912").value==="system";
            checks.menuGlass=[...document.querySelectorAll(".menu91,.hold-dialog,.app-picker")].every(e=>glass(getComputedStyle(e)));
            q('[data-show="controls"]').click();state.online=true;renderHome91(state);q("#peer-toggle").click();checks.menuOpens=!q("#peer-items").hidden&&q("#peer-toggle").getAttribute("aria-expanded")==="true";document.dispatchEvent(new KeyboardEvent("keydown",{key:"Escape",bubbles:true}));checks.menuEscape=q("#peer-items").hidden&&q("#peer-toggle").getAttribute("aria-expanded")==="false";
            q('[data-show="workbench"]').click();state.cal={};state.workbench=[{id:"sys.win",kind:"system",label:"Win"},{id:"launch.fixture",kind:"launch",label:"Fixture app",displayName:"Fixture app"},{id:"edit.save",kind:"key",label:"Save"}];state.systemTiles=["sys.win"];renderWorkbench(state);
            checks.workbenchNormal=!q("#system-grid .wb-delete")&&!q("#apps-grid .wb-delete")&&!q("#apps-grid .wb-tile").disabled;
            q("#tile-edit").click();const sysDelete=q("#system-grid .wb-delete"),appDelete=q("#apps-grid .wb-delete"),dr=sysDelete?.getBoundingClientRect(),ar=appDelete?.getBoundingClientRect();checks.workbenchRemove=!!sysDelete&&!!appDelete&&dr.width>=47.5&&dr.height>=47.5&&ar.width>=47.5&&ar.height>=47.5&&!!sysDelete.getAttribute("aria-label")&&!!appDelete.getAttribute("aria-label");checks.workbenchNoRun=q("#system-grid .wb-tile").disabled&&q("#apps-grid .wb-tile").disabled&&q("#group-launch").disabled&&!q("#editor-grid .wb-delete");appDelete.click();checks.workbenchConfirmGuard=!q("#wb-remove-app-dialog").open;sysDelete.click();checks.workbenchUntrustedSystem=Array.isArray(tileDraft)&&tileDraft.length===1&&!!q("#system-grid .wb-delete");updateTileDraft([]);checks.workbenchEmpty=Array.isArray(tileDraft)&&tileDraft.length===0&&!q("#system-grid .wb-delete");q("#tile-edit").click();checks.workbenchDone=!tileEditing;
            const pass=Object.values(checks).every(Boolean);chrome.webview.postMessage(JSON.stringify({token:` + string(token) + `,action:"isolated-proof",pass,detail:JSON.stringify({checks,width:track?.width,height:track?.height,row:row?.height,forced,reduceTransparency,canBlur,pickers,menus})}));},650);
            })()`)
		}
	}
	if emptySave != 1 || unexpectedActions != 0 {
		t.Fatalf("workbench fixture empty saves=%d unexpected actions=%d", emptySave, unexpectedActions)
	}
	if !ready || !proof {
		t.Fatalf("native ready=%v proof=%v failure=%s", ready, proof, detail)
	}
	t.Log("Native WebView2 token-bound ready; rendered lamp canvas and all four pages, relocated connection shortcut, diagnostic navigation and 14 accessible permission switches (54×30, full row hit target, dependencies and offline) succeeded; no application/service/hardware initialization")
}
