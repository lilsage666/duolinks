// Local presentation only: never translate the protocol, user/app names or typed text.
const enCatalog=__EN_CATALOG__;
const allowedLocales=['system','zh-CN','en'];
const normalizeUI=tag=>/^zh(?:$|-)/i.test(tag||'')?'zh-CN':'en';
let languageChoice='__LOCALE_PREF__',systemLanguage='__SYSTEM_LOCALE__', currentLocale='';
if(!allowedLocales.includes(languageChoice))languageChoice='system';
if(!['en','zh-CN'].includes(systemLanguage))systemLanguage=normalizeUI(navigator.language);
const initialLocale=()=>languageChoice==='system'?systemLanguage:languageChoice;
const ui=s=>{
 if(currentLocale!=='en'||typeof s!=='string')return s;
 const k=s.trim();if(!Object.hasOwn(enCatalog,k))return s;
 return s.replace(k,()=>enCatalog[k]);
};
const formattedMessages=Object.entries(enCatalog).filter(([k])=>/%(?:\.1f|[dsw])/.test(k)).map(([k,v])=>{
 const spec=/%(?:\.1f|[dsw]|%)/g; const esc=x=>x.replace(/[.*+?^${}()|[\]\\]/g,'\\$&');
 let a='',at=0;for(const m of k.matchAll(spec)){a+=esc(k.slice(at,m.index))+(m[0]==='%%'?'%':m[0]==='%d'?'(-?\\d+)':m[0]==='%.1f'?'(-?\\d+(?:\\.\\d+)?)':'(.+)');at=m.index+m[0].length}
 return [new RegExp('^'+a+esc(k.slice(at))+'$'),v]
});
const statusPrefixes=['已保存：','启动设置失败：','局域网启动设置失败：','无法读取启动项：','无法监听 ','原色彩曲线恢复待确认：','正在监听 ','无法检查duolinks重复运行：'];
function statusUI(s){
 if(currentLocale!=='en'||typeof s!=='string'||!/[\u3400-\u9fff]/.test(s))return s;
 const plain=ui(s);if(plain!==s)return plain;
 for(const [r,v] of formattedMessages){const m=s.match(r);if(m){let i=0;return v.replace(/%(?:\.1f|[dsw]|%)/g,p=>p==='%%'?'%':m[++i])}}
 for(const p of statusPrefixes){if(s.startsWith(p))return ui(p).trimEnd()+' '+statusUI(s.slice(p.length))}
 const parts=s.split(/( · |；)/);if(parts.length>1)return parts.map(x=>x==='；'?'; ':ui(x)).join('');
 return s;
}
const staticStrings=[];
function rememberInterface(){
 const walker=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);
 for(let n; n=walker.nextNode();){if(!n.parentElement?.closest('script,style,textarea')&&Object.hasOwn(enCatalog,n.nodeValue.trim()))staticStrings.push([n,null,n.nodeValue])}
 for(const e of document.querySelectorAll('[aria-label],[placeholder],[title],[alt]'))for(const k of ['aria-label','placeholder','title','alt']){
  const s=e.getAttribute(k);if(s&&Object.hasOwn(enCatalog,s.trim()))staticStrings.push([e,k,s]);
 }
}
function showLanguage(){
 const next=initialLocale();const changed=currentLocale!==next;
 currentLocale=next;document.documentElement.lang=next;
 if(changed){for(const [n,k,s] of staticStrings){if(!n.isConnected)continue;const value=ui(s);if(k)n.setAttribute(k,value);else n.nodeValue=value}}
 document.getElementById('ui-language').value=languageChoice;
 return changed;
}
rememberInterface();showLanguage();
