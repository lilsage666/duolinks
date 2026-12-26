const assert=require('node:assert/strict'),g=require('./optical-v29.js');
const image=g.texture();assert.equal(image.length,384*832*4);assert.strictEqual(image,g.texture());
let low=255,high=0;for(let i=0;i<image.length;i+=4){low=Math.min(low,image[i]);high=Math.max(high,image[i]);assert.equal(image[i+3],255)}
assert.ok(high-low>=7);
const top=g.ray(100,3,200,100,24),left=g.ray(3,50,200,100,24),center=g.ray(100,50,200,100,24),corner=g.ray(10,10,200,100,24);
assert.ok(top.y>3&&left.x>3&&corner.x>10&&corner.y>10);assert.equal(center.x,100);assert.equal(center.y,50);
const w=320,h=220,src=new Uint8ClampedArray(w*h*4);
for(let y=0;y<h;y++)for(let x=0;x<w;x++){const v=Math.floor((x+y)/18)%2===0?220:96,i=(y*w+x)*4;src.set([v,v,v,255],i)}
const warped=g.raster(src,w,h,200,100,200,100,24,1,60,60,1,1,false,true),flat=g.raster(src,w,h,200,100,200,100,24,1,60,60,1,1,false,false);
let changed=0,centerChanged=0;for(let y=0;y<100;y++)for(let x=0;x<200;x++){const i=(y*200+x)*4;if(Math.abs(warped[i]-flat[i])>10){changed++;if(x>12&&x<188&&y>12&&y<88)centerChanged++}}
assert.ok(changed>100);assert.equal(centerChanged,0);
const c=g.opticalColor([255,255,255],center,false),selected=g.opticalColor([255,255,255],center,true),muted=g.opticalColor([246,245,244],center,false),mutedSelected=g.opticalColor([246,245,244],center,true);assert.deepEqual(c,[255,255,255]);assert.deepEqual(selected,[255,255,255]);assert.deepEqual(muted,[248,247,247]);assert.deepEqual(mutedSelected,[249,248,248]);
console.log(JSON.stringify({fieldMin:low,fieldMax:high,centerRay:center,edgeRay:top,distortedPixels:changed,interiorDistorted:centerChanged,crystalRGB:c,selectedRGB:selected,brightSilkRGB:muted,selectedSilkRGB:mutedSelected,source:'same Android V35.0.2 pearl-satin source: white tint, 77% normal/71% selected transmission'},null,2))
