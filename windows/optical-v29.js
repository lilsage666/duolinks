/* duolinks V30 — direct desktop CPU port of Android V30 OpticalGlass.java.
 * Only the app-authored 384×832 silk buffer is sampled. Never reads another
 * app, the desktop, WebView content, photographs or screen captures.
 * One-shot layout/scroll/visibility updates; no continuous rendering loop.
 */
(function(global){
"use strict";
const W=384,H=832,clamp=(x,a,b)=>Math.max(a,Math.min(b,x));
let field;
function texture(){
 if(field)return field;
 field=new Uint8ClampedArray(W*H*4);
 for(let y=0;y<H;y++)for(let x=0;x<W;x++){
  const u=x/W,v=y/H,t=u+.32*Math.sin(2*Math.PI*(v-.12))+.20*v;
  const a=Math.exp(-Math.pow((t-.24)/.16,2)),c=Math.exp(-Math.pow((t-.81)/.21,2)),high=Math.exp(-Math.pow((t-.50)/.18,2));
  const sheen=Math.exp(-Math.pow((t-.35)/.045,2))*(.8+.2*Math.cos(2*Math.PI*(v-.2)));
  const base=Math.round(255-25*a-18*c+6*high+9*sheen-2.2*Math.sin(Math.PI*v)),i=(y*W+x)*4;
  field[i]=clamp(base+1,228,255);field[i+1]=clamp(base,228,255);field[i+2]=clamp(base-1,228,255);field[i+3]=255;
 }
 return field;
}
function ray(x,y,w,h,r,density=1){
 const dx=x-w/2,dy=y-h/2,qx=Math.abs(dx)-(w/2-r),qy=Math.abs(dy)-(h/2-r),ox=Math.max(qx,0),oy=Math.max(qy,0),len=Math.hypot(ox,oy);
 const depth=r-len-Math.min(Math.max(qx,qy),0);let nx,ny;
 if(len>.0001){nx=(dx>=0?1:-1)*ox/len;ny=(dy>=0?1:-1)*oy/len}else if(qx>qy){nx=dx>=0?1:-1;ny=0}else{nx=0;ny=dy>=0?1:-1}
 const band=Math.min(6.5*density,Math.min(w,h)*.20),z=clamp(1-depth/Math.max(1,band),0,1),k=clamp(z/.42,0,1),bend=band*.92*k*k*(3-2*k)*(.65+.35*z);
 return {x:x-nx*bend,y:y-ny*bend,edge:z,light:-.62*nx-.78*ny};
}
function mix(src,tw,th,x,y){
 x=clamp(x,0,tw-1);y=clamp(y,0,th-1);const l=Math.floor(x),t=Math.floor(y),r=Math.min(tw-1,l+1),b=Math.min(th-1,t+1),u=x-l,v=y-t;
 const out=[0,0,0];
 for(let s=0;s<3;s++){const p0=src[(t*tw+l)*4+s]*(1-u)+src[(t*tw+r)*4+s]*u,p1=src[(b*tw+l)*4+s]*(1-u)+src[(b*tw+r)*4+s]*u;out[s]=Math.round(p0*(1-v)+p1*v)}
 return out;
}
function opticalColor(rgb,p,selected){
 const z=p.edge,light=p.light,inner=Math.exp(-Math.pow((z-.48)/.12,2)),outer=Math.exp(-Math.pow((z-.86)/.13,2));
 const white=(selected?.045:.015)+.98*outer*Math.max(0,light)+.035*inner*Math.max(0,-light),shade=5.5*outer*Math.max(0,-light)+.15*z;
 const smoothBias=1-.85*z,tint=(selected?.29:.23)*smoothBias,channel=(base)=>Math.round(clamp(base*(1-white)+255*white-shade,0,255));
 return [channel(rgb[0]*(1-tint)+255*tint),channel(rgb[1]*(1-tint)+255*tint),channel(rgb[2]*(1-tint)+255*tint)];
}
function raster(src,tw,th,rw,rh,w,h,r,density,bx,by,sx,sy,selected,warp=true){
 const out=new Uint8ClampedArray(rw*rh*4);
 for(let y=0;y<rh;y++)for(let x=0;x<rw;x++){
  const px=(x+.5)*w/rw,py=(y+.5)*h/rh,p=ray(px,py,w,h,r,density),c=opticalColor(mix(src,tw,th,bx+(warp?p.x:px)*sx,by+(warp?p.y:py)*sy),p,selected),i=(y*rw+x)*4;
  out[i]=c[0];out[i+1]=c[1];out[i+2]=c[2];out[i+3]=255;
 }
 return out;
}
// Common 32-second authored-silk drift. No screen capture or network input.
function phaseOffset(ms){const f=2*Math.PI*((Math.max(0,ms)%32000)/32000);return {x:32*Math.sin(f),y:20*(1-Math.cos(f))}}
const api={W,H,texture,ray,mix,opticalColor,raster,phaseOffset};
if(typeof module!=="undefined"&&module.exports){module.exports=api;return}
const root=document.querySelector(".app");if(!root)return;
const canvas=document.createElement("canvas");let ctx;
try{ctx=canvas.getContext("2d",{alpha:false})}catch(_){}
if(!ctx){global.DuoOptical29=Object.freeze({...api,setBackground(){},setWallpaper(){}});return}
function png(p,w,h){canvas.width=w;canvas.height=h;ctx.putImageData(new ImageData(p,w,h),0,0);return canvas.toDataURL("image/png")}
const PADX=34,PADY=42;
// Authored non-photographic material field. The base texture remains byte-identical.
const recipes0914={
 porcelain:[[209,221,229],[249,252,253],0],
 lunar:[[224,202,177],[255,247,232],1],
 forest:[[193,209,191],[244,246,231],2],
 midnight:[[17,29,48],[39,55,78],3],
 obsidian:[[23,22,24],[53,46,47],4]
};
let activeSkin0914="original",activePixels0914=null,silkArt;
function paintField0914(id) {
 const recipe=recipes0914[id],src=texture();
 if(!recipe)return src;
 const [lo,hi,kind]=recipe,out=new Uint8ClampedArray(W*H*4);
 for(let y=0;y<H;y++)for(let x=0;x<W;x++){
  const i=(y*W+x)*4,u=x/W,v=y/H;
  const silk=clamp((src[i+1]-228)/27,0,1);
  let detail=0;
  if(kind===0) detail=.17*Math.cos(5*u+3*v)+.08*Math.exp(-Math.pow((u-.8+.25*v)/.08,2));
  else if(kind===1) detail=.13*Math.cos(4*u-5*v)+.1*Math.cos(8*v+3*u);
  else if(kind===2) detail=.19*Math.sin(6*u+3*v+Math.sin(4*v))+.09*Math.cos(6*v);
  else if(kind===3) detail=.23*Math.sin(4*u+5*v)+.16*Math.exp(-Math.pow((v-.42-.09*Math.sin(u*5))/.12,2));
  else detail=.14*Math.cos(7*u+3*v)+.12*Math.exp(-Math.pow((u+.57*v-.73)/.10,2));
  const k=clamp(.22+.51*silk+detail,0,1);
  for(let c=0;c<3;c++)out[i+c]=lo[c]+(hi[c]-lo[c])*k;
  out[i+3]=255;
 }
 return out;
}
function materializeSkin0914(id){
 activePixels0914=paintField0914(id);
 const src=activePixels0914,pw=W+2*PADX,ph=H+2*PADY,expanded=new Uint8ClampedArray(pw*ph*4);
 for(let y=0;y<ph;y++)for(let x=0;x<pw;x++){const a=(clamp(y-PADY,0,H-1)*W+clamp(x-PADX,0,W-1))*4,b=(y*pw+x)*4;expanded.set(src.subarray(a,a+4),b)}
 silkArt='url("'+png(expanded,pw,ph)+'")';root.style.setProperty("--silk-image",silkArt);root.dataset.silk="sampled";
}
try{materializeSkin0914("original")}catch(_){return}
let pending=false,failed=false,cache=new WeakMap(),lastRoot="",mode="dynamic",active=true,phaseMs=0,timer=0,lastTime=0,wall=null,dragging=false,forceMotion=false;
const motion=matchMedia("(prefers-reduced-motion: reduce)");
function canAnimate(){return mode==="dynamic"&&active&&!document.hidden&&(!motion.matches||forceMotion)&&!dragging}
function syncTimer(){
 if(canAnimate()&&!timer){lastTime=performance.now();timer=setInterval(()=>{const n=performance.now();phaseMs=(phaseMs+Math.min(1000,Math.max(0,n-lastTime)))%32000;lastTime=n;schedule()},250)}
 else if(!canAnimate()&&timer){clearInterval(timer);timer=0}
 root.dataset.silkAnimating=String(!!timer);root.dataset.silkPause=mode!=="dynamic"?"static":document.hidden||!active?"inactive":dragging?"dragging":motion.matches&&!forceMotion?"reduced":"running"
}
function setSkin(id){
 if(id!=="original"&&!Object.hasOwn(recipes0914,id))id="original";
 if(id===activeSkin0914)return;
 try{materializeSkin0914(id);activeSkin0914=id;cache=new WeakMap();schedule()}catch(_){}
}
function setBackground(o={}){
 const next=["dynamic","static","wallpaper"].includes(o.mode)?o.mode:"dynamic",on=o.active!==false;forceMotion=o.forceMotion===true;
 if(mode!==next){mode=next;phaseMs=0;cache=new WeakMap();schedule()}
 if(active!==on){active=on;schedule()}
 syncTimer()
}
function setWallpaper(uri){
 if(typeof uri!=="string"||!uri.startsWith("data:image/jpeg;base64,")||uri.length>850000)return;
 const img=new Image();img.onload=()=>{try{
  if(img.naturalWidth<1||img.naturalHeight<1||img.naturalWidth>960||img.naturalHeight>960)return;
  const c=document.createElement("canvas");c.width=img.naturalWidth;c.height=img.naturalHeight;const x=c.getContext("2d",{willReadFrequently:true});if(!x)return;
  x.drawImage(img,0,0);const pixels=x.getImageData(0,0,c.width,c.height).data;
  wall={art:'url("'+uri+'")',pixels,w:c.width,h:c.height};cache=new WeakMap();schedule()
 }catch(_){wall=null;schedule()}};img.onerror=()=>{wall=null;schedule()};img.src=uri
}
function surface(el,rect,offset){
 let pixels=activePixels0914||texture(),tw=W,th=H,art=silkArt,scaleX=rect.width/W,scaleY=rect.height/H,px=-(PADX+offset.x)*scaleX,py=-(PADY+offset.y)*scaleY,ww=(W+2*PADX)*scaleX,hh=(H+2*PADY)*scaleY;
 let sx=1/scaleX,sy=1/scaleY,bx=offset.x,by=offset.y;
 if(mode==="wallpaper"&&wall){pixels=wall.pixels;tw=wall.w;th=wall.h;art=wall.art;const z=Math.max(rect.width/tw,rect.height/th);ww=tw*z;hh=th*z;px=(rect.width-ww)/2;py=(rect.height-hh)/2;sx=sy=1/z;bx=-px*sx;by=-py*sy}
 el.style.setProperty("--material-image",art);el.style.setProperty("--material-size",ww+"px "+hh+"px");el.style.setProperty("--material-pos",px+"px "+py+"px");
 return {rect,pixels,tw,th,sx,sy,bx,by}
}
global.DuoOptical29=Object.freeze({...api,setBackground,setWallpaper,setSkin,refresh:schedule});
const selector=".glass:not(.switch), .tab, .settings-tab, .wb-remote-item, .deviceicon, .status";
function selected(el){return el.matches(".primary,[aria-selected='true'],[aria-pressed='true']")}
function paint(){
 pending=false;if(failed||document.hidden)return;
 const reduced=document.body.classList.contains("reduced");
 const rr=root.getBoundingClientRect();if(rr.width<2||rr.height<2)return;
 const header=root.querySelector("header"),hr=header?.getBoundingClientRect();
 const offset=mode==="dynamic"?phaseOffset(phaseMs):{x:0,y:0};
 // Single invariant viewport crop, shared by page, fixed header, and every
 // button's optical sampling. Scrolling and content height never rescale it.
 const viewport={left:0,top:0,width:innerWidth,height:innerHeight};
 const material=surface(root,viewport,offset);
 surface(document.body,viewport,offset);
 if(hr&&hr.width>0&&hr.height>0){
  for(const k of ["--material-image","--material-size"])header.style.setProperty(k,root.style.getPropertyValue(k));
  const xy=root.style.getPropertyValue("--material-pos").split(" ").map(parseFloat);
  header.style.setProperty("--material-pos",(xy[0]-hr.left)+"px "+(xy[1]-hr.top)+"px");
 }
 const headerMaterial=material;
 root.dataset.material=mode==="wallpaper"&&wall?"wallpaper":"silk";

 const boundsKey=innerWidth+":"+innerHeight;
 if(boundsKey!==lastRoot){lastRoot=boundsKey;cache=new WeakMap()}
 try{
  for(const el of root.querySelectorAll(selector)){
   // Inactive tabs are transparent within the sampled nav rail; no stacked
   // fake layer. Accessible solid mode keeps CSS fallback and all controls.
   if(activeSkin0914!=="original"||reduced||((el.matches(".tab,.settings-tab"))&&!selected(el))){el.removeAttribute("data-optic");continue}
   const box=el.getBoundingClientRect(),w=box.width,h=box.height;
   if(w<2||h<2||box.bottom<-120||box.top>innerHeight+120)continue;
   const raw=getComputedStyle(el).borderTopLeftRadius;
   const radius=Math.max(1,Math.min(parseFloat(raw)||24,w/2,h/2));
   const sm=hr&&el.closest("header")?headerMaterial:material,sx=sm.sx,sy=sm.sy;const bx=(box.left-sm.rect.left)*sx+sm.bx,by=(box.top-sm.rect.top)*sy+sm.by,sel=selected(el);
   // Cache native-layout sample identity; input/status polling that leaves
   // layout unchanged does not redraw any glass or use a timer.
   const key=[bx,by,w,h,radius,sel?1:0,sx,sy].map(v=>Math.round(v*4)/4).join(":");
   if(cache.get(el)===key&&el.dataset.optic==="sampled")continue;
   // Android CPU fallback caps the maximum raster dimension at 220dp.
   const reduction=Math.max(1,Math.max(w,h)/220),rw=Math.max(2,Math.round(w/reduction)),rh=Math.max(2,Math.round(h/reduction));
   const pixels=raster(sm.pixels,sm.tw,sm.th,rw,rh,w,h,radius,1,bx,by,sx,sy,sel);
   el.style.setProperty("--lens-image",'url("'+png(pixels,rw,rh)+'")');el.dataset.optic="sampled";cache.set(el,key);
  }
 }catch(_){failed=true;for(const el of root.querySelectorAll("[data-optic]"))el.removeAttribute("data-optic");root.dataset.silk="fallback"}
}
function schedule(){if(pending||failed)return;pending=true;requestAnimationFrame(paint)}
try{if(typeof ResizeObserver==="function")new ResizeObserver(schedule).observe(root);
 const changed=records=>{if(records.some(m=>m.type==="childList"||m.oldValue!==m.target.getAttribute(m.attributeName)))schedule()};
 new MutationObserver(changed).observe(root,{subtree:true,childList:true,attributes:true,attributeOldValue:true,attributeFilter:["hidden","aria-selected","aria-pressed","aria-checked","class"]});
 new MutationObserver(changed).observe(document.body,{attributes:true,attributeOldValue:true,attributeFilter:["class"]});
 window.addEventListener("resize",schedule,{passive:true});window.addEventListener("scroll",schedule,{passive:true,capture:true});document.addEventListener("visibilitychange",()=>{syncTimer();schedule()});motion.addEventListener?.("change",()=>{syncTimer();schedule()});document.addEventListener("pointerdown",e=>{if(e.isTrusted){dragging=true;syncTimer()}},{passive:true});for(const name of ["pointerup","pointercancel"])window.addEventListener(name,()=>{dragging=false;syncTimer()},{passive:true});window.addEventListener("blur",()=>{dragging=false;syncTimer()});window.addEventListener("pagehide",()=>{if(timer)clearInterval(timer);timer=0});syncTimer();schedule()
}catch(_){root.dataset.silk="fallback"}
})(typeof window!=="undefined"?window:globalThis);
