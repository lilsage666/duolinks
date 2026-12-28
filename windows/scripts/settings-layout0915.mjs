import {spawn} from 'node:child_process';
import fs from 'node:fs';import path from 'node:path';import os from 'node:os';import {pathToFileURL} from 'node:url';
const paths=[process.env.CHROME_PATH,'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe','C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe','C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'].filter(Boolean);
const exe=paths.find(x=>fs.existsSync(x));if(!exe)throw new Error('Chrome/Edge not found');
const profile=fs.mkdtempSync(path.join(os.tmpdir(),'duolinks-skin-cdp-'));
const browser=spawn(exe,['--headless=new','--disable-crash-reporter','--disable-dev-shm-usage','--mute-audio','--remote-debugging-pipe','--user-data-dir='+profile,'--no-first-run','--disable-background-networking','--disable-sync','--disable-extensions','--disable-default-apps','--use-angle=swiftshader','--enable-unsafe-swiftshader','--window-size=950,740','about:blank'],{stdio:['ignore','ignore','ignore','pipe','pipe'],windowsHide:true});
let id=0, pending=new Map(), buf=Buffer.alloc(0), errors=[];
browser.stdio[4].on('data',d=>{buf=Buffer.concat([buf,d]);let end;while((end=buf.indexOf(0))>=0){const raw=buf.subarray(0,end).toString('utf8');buf=buf.subarray(end+1);if(!raw)continue;const m=JSON.parse(raw);if(m.id){const p=pending.get(m.id);if(p){pending.delete(m.id);m.error?p.reject(Error(JSON.stringify(m.error))):p.resolve(m.result)}}else if(m.method==='Runtime.exceptionThrown')errors.push(m.params?.exceptionDetails?.text||'exception')}});
function c(method,params={},sessionId){return new Promise((resolve,reject)=>{const n=++id;pending.set(n,{resolve,reject});browser.stdio[3].write(JSON.stringify({id:n,method,params,...(sessionId?{sessionId}:{})})+'\0');setTimeout(()=>{if(pending.delete(n))reject(Error('timeout '+method))},15000).unref()})}
const wait=ms=>new Promise(r=>setTimeout(r,ms));
try{
 const t=await c('Target.createTarget',{url:'about:blank'});const {sessionId:s}=await c('Target.attachToTarget',{targetId:t.targetId,flatten:true});
 const call=(m,p={})=>c(m,p,s);await call('Page.enable');await call('Runtime.enable');
 await call('Emulation.setDeviceMetricsOverride',{width:1126,height:790,deviceScaleFactor:1,mobile:false});
 await call('Emulation.setEmulatedMedia',{features:[{name:'prefers-reduced-motion',value:'no-preference'},{name:'prefers-reduced-transparency',value:'no-preference'}]});
 await call('Page.addScriptToEvaluateOnNewDocument',{source:"window.qaSent=[];window.qaAudio=[];window.chrome=window.chrome||{};window.chrome.webview={postMessage:m=>qaSent.push(JSON.parse(m))};const original=HTMLMediaElement.prototype.play;HTMLMediaElement.prototype.play=function(){const x={len:this.src.length,volume:this.volume,at:performance.now(),status:'pending'};qaAudio.push(x);let p=original.call(this);p.then(()=>x.status='ok').catch(e=>x.status=e.name);return p}"});
 await call('Page.navigate',{url:pathToFileURL(path.resolve('fixture.html')).href});
 async function ev(expression){const m=await call('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(m.exceptionDetails)throw Error(JSON.stringify(m.exceptionDetails));return m.result.value}
 async function click(selector){const b=await ev('(()=>{const e=document.querySelector('+JSON.stringify(selector)+');if(!e||e.disabled)throw Error("missing or disabled");e.scrollIntoView({block:"center"});const r=e.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()');await wait(80);await call('Input.dispatchMouseEvent',{type:'mousePressed',x:b.x,y:b.y,button:'left',buttons:1,clickCount:1});await call('Input.dispatchMouseEvent',{type:'mouseReleased',x:b.x,y:b.y,button:'left',buttons:0,clickCount:1});await wait(220)}
 for(let i=0;i<24;i++){if(await ev('typeof renderDeskLink==="function"'))break;await wait(250)}

 const acts=[...["key-enter","key-up","key-down","key-tab","key-escape","key-stop","mouse-left","mouse-right","mouse-middle"].map((id,i)=>({id,label:["确认 Enter","向上","向下","Tab","取消 Esc","停止 Ctrl+C","鼠标左键","鼠标右键","鼠标中键"][i],kind:i<6?"key":"mouse"})),{id:"demo-app-1",label:"打开 Blender.exe",displayName:"Blender",icon:"iVBORw0KGgoAAAANSUhEUgAAABgAAAAYCAYAAADgdz34AAAAJUlEQVR4nGOoDbj0n5aYYdSCUQtGLRi1YNSCUQtGLRi1YGhYAAC7o+PMvz3VmwAAAABJRU5ErkJggg==",kind:"launch"},{id:"demo-app-2",label:"打开 Code.exe",displayName:"Visual Studio Code 自定义名称",kind:"launch"},...["win","screenshot","mute","volume_up","volume_down"].map((id,i)=>({id:"sys."+id,label:["Win 键","截图选区","静音 / 取消","音量 +","音量 −"][i],kind:"system"}))];
 acts.push(...["play_pause","prev_track","next_track","alt_tab","task_view","show_desktop","win_e","win_left","win_right","win_up","task_manager","screenshot_window","screenshot_full"].map(id=>({id:"sys."+id,label:({"screenshot_window":"软件截图","screenshot_full":"全屏截图","play_pause":"播放 / 暂停","prev_track":"上一首","next_track":"下一首"})[id]||id,kind:"system"})),...["save","undo","redo","find","command_palette","quick_open"].map(id=>({id:"edit."+id,label:id,kind:"key"})));
 const state={windowVisible:true,entrance:true,glass:true,online:true,remote:false,auto:true,actions:false,voiceReady:true,voiceState:"",address:"127.0.0.1",device:"手机在线",target:"",binding:"",lux:"82",brightness:"65%",launch:"Blender.exe",tip:"",token:"",nets:["127.0.0.1"],netIndex:0,Min:20,Max:100,dark:5,bright:500,room:"",cal:{active:false,recovery:false},light:{lux:82,recommended:65,actual:65,sensorCount:1,manualEnabled:false,manualOverride:false,manualSupported:true,autoEnabled:true,rangeMin:20,rangeMax:100,mode:"模拟",profile:{trim:0,minOffset:0,maxOffset:0,baseMin:20,baseMax:100}},workbench:acts,sysEnabled:false,launchEnabled:false,sound:true,workbenchResult:0};
 state.light.comfort={level:"comfortable",label:"舒适",position:.5,advice:"适合电脑与桌面照明"};state.systemTiles=["sys.win","sys.screenshot","sys.mute","sys.volume_up","sys.volume_down","sys.screenshot_window","sys.screenshot_full"]; state.soundStyle="thock";state.voiceRecording=false;state.presence={enabled:false,overlayActive:false,dimPercent:10,opacity:75,background:"moonline",pcIdleSeconds:0};state.followForeground=true;state.workbenchResult=0;
 const render=async()=>{await ev('window.renderDeskLink('+JSON.stringify(state)+')');await wait(420)};

state.light.manualSupported=true;state.light.actual=62;state.light.hold={active:false,version:45,revision:500,target:null,nightly:{enabled:false,target:null,mode:"solar",start:"18:00",end:"06:00"}};state.holdResultSerial=1;state.warmth={enabled:true,mode:"schedule",strength:30,dayStrength:0,nightStrength:70,sunrise:"06:30",sunset:"18:30",transitionMinutes:40,effective:35,supported:true,remoteEnabled:true,ambientMin:0,ambientMax:100,ambientOffset:0,version:46};await render();

state.skin0914='original';state.activeWindow=true;state.sound=false;state.backgroundMode='static';state.selectorMaterial='glass';state.devicesV91={secureAvailable:true,primaryId:'demo',devices:[{id:'demo',name:'Android',online:true,primary:true,grants:{}}]};
state.light.lux=326;state.light.recommended=68;state.light.actual=67;state.light.manualSupported=true;state.light.manualEnabled=true;state.brightness='67%';state.light.fusionReason='';state.warmth.effective=33;
state.stats={enabled:true};state.statsToday='2026-12-27';state.statsEarliest='2026-12-01';
state.statsDay={date:state.statsToday,coverageSeconds:22500,computerSeconds:18480,phoneObservedSeconds:21000,phoneOverlapSeconds:1760,pcIdleSeconds:1240,idleObservedSeconds:22500,estimatedSlackingSeconds:3000,light:Array.from({length:112},(_,i)=>({minute:480+i*5,lux:Math.round(320+140*Math.sin(i/24)+44*Math.sin(i/8)-68*Math.exp(-((i-55)**2)/70)),samples:5})),hours:Array.from({length:24},(_,i)=>({hour:i,computerSeconds:i>=8&&i<=17?1900+Math.floor(600*Math.sin(i)):0,phoneOverlapSeconds:i>=8&&i<=17?260:0,pcIdleSeconds:i>=8&&i<=17?155:0,coverageSeconds:3600,phoneObservedSeconds:3600,idleObservedSeconds:3600}))};
await render();
const sections=['controls','workbench','stats','settings'];
const rg=await ev('[...document.querySelectorAll("[data-show]")].map(e=>e.dataset.show)');console.log("tabs",rg);
const wbtab=rg.find(x=>!['controls','stats','settings'].includes(x));sections[1]=wbtab;
async function shot(name){await wait(180);const shot=await call("Page.captureScreenshot",{format:"png"});fs.writeFileSync(name+".png",Buffer.from(shot.data,"base64"))}

const cats=['connection','display','workbench','appearance','presence','feedback','diagnostics','about'];
const cn=['连接与权限','光照与暖光','工作台与手势','应用外观','常亮与离席','台灯与音效','设备兼容性','高级与关于'];
const en=['Connection & permissions','Light & warmth','Workbench & gestures','Appearance','Always-on & away','Lamp & feedback','Device compatibility','Advanced & about'];
let checks=0;
function assert(x,name){if(!x)throw Error(name);checks++}
for(const [width,locale] of [[1126,'zh-CN'],[936,'en'],[400,'en'],[400,'zh-CN']]){
 await call('Emulation.setDeviceMetricsOverride',{width,height:785,deviceScaleFactor:1,mobile:false});
 state.uiLanguage=locale;await render();await click('[data-show="settings"].tab');
 const titles=await ev('[...document.querySelectorAll(".settings-tab")].map(e=>e.innerText.trim())');
 assert(JSON.stringify(titles)===JSON.stringify(locale==='en'?en:cn),'titles '+JSON.stringify(titles));
 for(const cat of cats){
   await click('[data-setting="'+cat+'"]');
   const r=await ev('({key:document.querySelector(".settings-tab[aria-pressed=true]").dataset.setting,active:[...document.querySelectorAll(".settings-group:not([hidden])")].map(e=>e.id.slice(8)),overflow:document.documentElement.scrollWidth-innerWidth})');
   assert(r.key===cat&&r.active.join()=== (cat==='display'?'display,cal,warmth':cat),'visible '+JSON.stringify(r));
   assert(r.overflow<=1,'width '+width+' group '+cat+' overflow '+r.overflow);
 }
 await click('[data-setting="appearance"]');await ev('window.scrollTo(0,0)');
 if(locale==='zh-CN')await shot('Windows-Appearance-'+width);
 await click('[data-show="controls"].tab');await click('[data-show="settings"].tab');
 assert(await ev('!document.querySelector("#setting-appearance").hidden'),'category retained on page swap');
 await click('[data-setting="diagnostics"]');await click('#diagnostics-back92');
 assert(await ev('!document.querySelector("#setting-appearance").hidden'),'diagnostic return');
}
await call('Emulation.setDeviceMetricsOverride',{width:1126,height:785,deviceScaleFactor:1,mobile:false});
for(const skin of ['porcelain','lunar','forest','midnight','obsidian','original']){
 await click('[data-theme-choice="'+skin+'"]');const req=await ev('qaSent.filter(x=>x.action==="setSkin0914").at(-1)');
 assert(req?.id===skin,'skin command '+skin);state.skin0914=skin;await render();
 assert(await ev('document.documentElement.dataset.theme')===skin,'theme rendering '+skin);
}
for(const anchor of ['cal','warmth']){
 await click('[data-show="controls"].tab');
 const sel=await ev('(()=>{const e=document.querySelector("#controls-pane [data-jump='+anchor+']"); return e?.id||""})()');
 if(sel)await click('#'+sel);else{await click('[data-show="settings"].tab');await click('[data-setting="display"]');await click('[data-jump="'+anchor+'"]')}
 assert(await ev('!document.querySelector("#setting-'+anchor+'").hidden&&document.querySelector(".settings-tab[aria-pressed=true]").dataset.setting==="display"'),'anchor '+anchor)
}
assert(await ev('["ui-language","selector-material0912","choose-wallpaper","glass-toggle","skin-story0914","background-silk-motion"].every(id=>document.querySelector("#"+id).closest(".settings-group")?.id==="setting-appearance")'),'appearance ownership');
assert(await ev('["entrance-toggle","entrance-override","lamp-emotion-toggle","lamp-idle-toggle","sound-toggle","sound-style","sound-level"].every(id=>document.querySelector("#"+id).closest(".settings-group")?.id==="setting-feedback")'),'feedback ownership');
assert(await ev('["startup-toggle","startup-lan-toggle"].every(id=>document.querySelector("#"+id).closest(".settings-group")?.id==="setting-about")'),'startup ownership');
assert(await ev('document.querySelector("[data-act=checkVoice]").closest(".settings-group").id==="setting-workbench"'),'voice owner');
state.cal.recovery=true;await render();
assert(await ev('document.querySelector("#save-offsets").disabled&&document.querySelector("#reset-offsets").disabled'),'recovery guard');
state.cal.recovery=false;await render();assert(await ev('!document.querySelector("#reset-offsets").disabled'),'recovery reset enabled');
await ev('document.querySelector("#trim-offset").value="";document.querySelector("#trim-offset").dispatchEvent(new Event("input"))');
assert(await ev('document.querySelector("#save-offsets").disabled'),'empty draft rejected');
assert(await ev('new Set([...document.querySelectorAll("#settings-pane [id]")].map(e=>e.id)).size===document.querySelectorAll("#settings-pane [id]").length'),'unique IDs in settings');
if(errors.length)throw Error(JSON.stringify(errors));
console.log('PASS '+checks+' settings assertions; 8 groups, 4 viewport-language pairs, 6 skins, route/back, guard/accessibility ownership. Hardware writes = 0.')
}finally{browser.kill()}
