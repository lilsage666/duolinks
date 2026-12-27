/* Recreate deterministic non-secret fixture using exact Windows embedded QR91 encoder. */
const fs=require("fs"), vm=require("vm"), path=require("path");
const html=fs.readFileSync(process.argv[2],"utf8");
const start=html.indexOf("const QR91=(()=>"), end=html.indexOf("let qrValue91=",start);
if(start<0||end<0)throw Error("PC encoder missing");
const code=Buffer.alloc(32,7).toString("base64url"), pin="sha256/"+Buffer.alloc(32,9).toString("base64"), v={code,host:"192.168.31.42",pin,port:8766,serverId:"00112233445566778899aabbccddeeff",v:91};
const payload=JSON.stringify(v);
const result=vm.runInNewContext(html.slice(start,end)+"; const q=new QR91(-1,0);q.addData(text);q.make();Array.from({length:q.getModuleCount()},(_,r)=>Array.from({length:q.getModuleCount()},(_,c)=>q.isDark(r,c)))",{text:payload});
const scale=5,margin=4,n=(result.length+8)*scale,bytes=Buffer.alloc(n*n,255);
for(let y=0;y<result.length;y++)for(let x=0;x<result.length;x++)if(result[y][x])for(let b=0;b<scale;b++)for(let a=0;a<scale;a++)bytes[(y*scale+margin*scale+b)*n+x*scale+margin*scale+a]=0;
const out=process.argv[3];fs.writeFileSync(path.join(out,"pair-v91.y"),bytes);fs.writeFileSync(path.join(out,"pair-v91.json"),JSON.stringify({width:n,height:n,text:payload}));
console.log("PC QR fixture",n,result.length,"modules");
