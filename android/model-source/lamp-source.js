/* duolinks V6 — Orbit • original sculpted geometry. Three.js r160.1. */
const T=module.exports;
const clamp=(x,a,b)=>Math.min(b,Math.max(a,x));
// One startup lottery per renderer document; idle uses a genuine truncated normal.
function sampleIdleDelay(random=Math.random){let v;do{const u=Math.max(Number.MIN_VALUE,random()),w=random();v=20+4*Math.sqrt(-2*Math.log(u))*Math.cos(2*Math.PI*w)}while(v<10||v>30||!Number.isFinite(v));return v*60000}
function rareEntrance(random=Math.random){return random()<.01}
const state={skin:'original',lux:null,mode:'auto',brightness:null,warmth:null,enhanced:false,continuous:false,emotionEnabled:true,idleEnabled:true,paused:false,ambient:false,inst:null,entrancePlayed:false,entranceRare:rareEntrance(),idleDelay:sampleIdleDelay(),lastActivity:performance.now()};
// v0.91.4 | Orbit finish collection. Local cosmetic settings only; never hardware input.
// sRGB swatches: bell, arm, base, sleeve, hinge, foot, inner enamel, motif, cool haze,
// warm haze, studio fill. Surface families are separate from the interaction light.
const finishes=Object.freeze({
 porcelain:{sw:[0xc3d4d9,0xaac1ca,0xd5e1e2,0xb2bfc7,0x718795,0x485763,0xf0f4f0,0x557b90,0xb8cddc,0xf6ba64,0xddeaf4],rough:.22,metal:.018,coat:.65,coatR:.15,baseR:.28,trimR:.23,trimM:.87},
 lunar:{sw:[0x8b2729,0xa2332f,0x8e2427,0xc39855,0xac7e41,0x472926,0xffe2a7,0xecc16e,0xcec4bd,0xf3a332,0xffe9cf],rough:.24,metal:.05,coat:.67,coatR:.14,baseR:.21,trimR:.25,trimM:.78},
 forest:{sw:[0x718a70,0x8b9b80,0x596e59,0xa28a5d,0x6d684a,0x38473b,0xe2e2c8,0xd1d0ac,0xbfcbc0,0xebbc68,0xe0ebe3],rough:.53,metal:.005,coat:.12,coatR:.42,baseR:.5,trimR:.38,trimM:.65},
 midnight:{sw:[0x243951,0x425870,0x20344a,0x92a2b4,0x60768c,0x2b3341,0xd6e0e2,0xa4c0cc,0x9ebddd,0xf4b561,0xdae7ff],rough:.38,metal:.35,coat:.26,coatR:.26,baseR:.38,trimR:.27,trimM:.82},
 obsidian:{sw:[0x322e31,0x403d40,0x332e30,0xba815f,0x8f634c,0x262526,0xe6c7b0,0xc89169,0xc1bcc9,0xf0aa65,0xf3dfd7],rough:.38,metal:.55,coat:.30,coatR:.27,baseR:.34,trimR:.25,trimM:.83}
});
const validSkin=id=>typeof id==='string'&&(id==='original'||Object.prototype.hasOwnProperty.call(finishes,id));
function setSkin(id){if(!validSkin(id))return false;if(state.skin===id)return true;state.skin=id;state.inst?.applyFinish(id);return true}
// Lathe UV artwork. One 512x256 texture for the active finish, no new meshes, timers or draw loops.
function finishGlaze(id,sw){
 const c=document.createElement('canvas');c.width=512;c.height=256;const g=c.getContext('2d');if(!g)return null;
 const css=n=>'#'+n.toString(16).padStart(6,'0');g.fillStyle=css(sw[0]);g.fillRect(0,0,512,256);
 // Lathe profile doubles back behind the rolled lip. Lighter inner enamel below the lip
 // keeps a dark shade from swallowing the working bulb, including in ambient/AOD view.
 g.fillStyle=css(sw[6]);g.fillRect(0,0,512,115);
 g.strokeStyle=g.fillStyle=css(sw[7]);g.lineCap='round';g.lineJoin='round';
 const path=(f,w,a=1)=>{g.beginPath();f();g.lineWidth=w;g.globalAlpha=a;g.stroke();g.globalAlpha=1;};
 const rule=(y,w,a=1)=>path(()=>{g.moveTo(0,y);g.lineTo(512,y)},w,a);
 const dot=(x,y,r,a=1)=>{g.beginPath();g.arc(x,y,r,0,2*Math.PI);g.globalAlpha=a;g.fill();g.globalAlpha=1;};
 if(id==='lunar'){
   // Original mirrored ram-horn cartouches, not a borrowed zodiac mark. Each horn turns
   // inward toward a little lozenge; twin fine gilt lines continue around the edge.
   rule(145,2,.96);rule(149,.85,.78);rule(205,.85,.68);
   for(let i=0;i<4;i++){const x=64+128*i;for(const d of [-1,1]){
     path(()=>{g.moveTo(x+d*3,168);g.bezierCurveTo(x+d*9,175,x+d*8,193,x+d*22,194);g.bezierCurveTo(x+d*36,195,x+d*40,179,x+d*31,173);g.bezierCurveTo(x+d*23,169,x+d*16,177,x+d*21,182);g.bezierCurveTo(x+d*23,185,x+d*27,182,x+d*26,180)},2.65,.99);
     path(()=>{g.moveTo(x+d*6,167);g.bezierCurveTo(x+d*16,162,x+d*27,161,x+d*39,167)},1.45,.90);
   }path(()=>{g.moveTo(x,153);g.lineTo(x+3.2,159);g.lineTo(x,165);g.lineTo(x-3.2,159);g.closePath()},1.4,.95);dot(x+64,177,2.1,.90)}
 }else if(id==='porcelain'){
   rule(145,1.35,.76);rule(149,.75,.55);
   for(let j=0;j<3;j++)path(()=>{for(let x=0;x<=512;x+=2){const y=171+4.5*j+(5+.7*j)*Math.sin(x*Math.PI/64+.41*j)+1.6*Math.sin(x*Math.PI/32+.23*j);if(x===0)g.moveTo(x,y);else g.lineTo(x,y)}},1.10,j===1?.56:.42);
 }else if(id==='forest'){
   rule(146,1.2,.64);
   for(let i=0;i<8;i++){const x=64*i+11;path(()=>{g.moveTo(x,161);g.quadraticCurveTo(x+13,166,x+30,187)},1.6,.84);
     for(let j=0;j<4;j++){const u=x+4+j*5,y=163+j*4;path(()=>{g.moveTo(u-1,y-7);g.lineTo(u+3,y+3);g.lineTo(u+12,y+3)},1.25,.78)}}
 }else if(id==='midnight'){
   rule(145,1.1,.72);
   for(let i=0;i<4;i++){const x=128*i;const p=[[4,174],[20,183],[36,170],[56,191],[71,185]];path(()=>p.forEach(([u,v],j)=>j?g.lineTo(x+u,v):g.moveTo(x+u,v)),.8,.70);for(const [u,v] of p)dot(x+u,v,1.7,.91);dot(x+96,167,1.1,.76);dot(x+113,187,.86,.85)}
 }else{
   rule(145,1.65,.96);rule(151,.85,.65);
   // A sparse engraved guilloche rail, not a busy repeating texture.
   for(let i=0;i<8;i++){const x=64*i;for(let j=0;j<3;j++)path(()=>{g.moveTo(x+6,161+3*j);g.lineTo(x+21,175+3*j);g.lineTo(x+34,163+3*j)},1.12,.81-.12*j)}
 }
 const tex=new T.CanvasTexture(c);tex.colorSpace=T.SRGBColorSpace;tex.wrapS=T.RepeatWrapping;return tex;
}

const owns=(o,k)=>Object.prototype.hasOwnProperty.call(o,k);
function setAppearance(part){
 if(!part||typeof part!=='object'||Array.isArray(part))return false;
 if(owns(part,'skin'))setSkin(part.skin);
 if(part.mode==='auto'||part.mode==='manual')state.mode=part.mode;
 if(typeof part.enhanced==='boolean')state.enhanced=part.enhanced;
 if(typeof part.continuous==='boolean')state.continuous=part.continuous;
 for(const [k,max] of [['lux',1000000],['brightness',100],['warmth',100]]){
  if(owns(part,k)){const v=part[k];if(v===null)state[k]=null;else if(typeof v==='number'&&Number.isFinite(v))state[k]=clamp(v,0,max);}
 }
 state.inst?.updateAppearance();return true;
}
function normalized(lux){return lux==null?.12:clamp(Math.log1p(Math.max(0,lux)/7)/Math.log1p(500/7),0,1)}
function appearanceBrightness(){return state.mode==='manual'?(state.brightness==null?.12:.06+.94*clamp((state.brightness-20)/80,0,1)):normalized(state.lux)}
function appearanceWarmth(){return state.warmth==null?.38:clamp(state.warmth/100,0,1)}
function createLamp(){
 const root=new T.Group();root.name='Orbit Desk Lamp';
 const ivory=new T.MeshPhysicalMaterial({color:0xd9d3c8,roughness:.34,metalness:.015,clearcoat:.18,clearcoatRoughness:.38});
 const ceramic=new T.MeshPhysicalMaterial({color:0xe4ded3,roughness:.41,metalness:.015,clearcoat:.12,clearcoatRoughness:.45});
 const inner=new T.MeshPhysicalMaterial({color:0xf5eee1,roughness:.46,metalness:.01,side:T.DoubleSide});
 const silver=new T.MeshStandardMaterial({color:0x928f87,roughness:.24,metalness:.82});
 const satin=new T.MeshStandardMaterial({color:0xb5ad9f,roughness:.32,metalness:.68});
 const rubber=new T.MeshStandardMaterial({color:0x44423f,roughness:.72});
 const white=new T.MeshStandardMaterial({color:0xddd5c3,roughness:.49});
 const core=new T.MeshPhysicalMaterial({color:0xe6dbc8,roughness:.29,metalness:0,emissive:0xffa300,emissiveIntensity:.08,clearcoat:.32,clearcoatRoughness:.18});
 const glass=new T.MeshPhysicalMaterial({color:0xfff0d9,roughness:.18,metalness:0,transparent:true,opacity:.22,depthWrite:false,clearcoat:1,clearcoatRoughness:.11,reflectivity:.75,emissive:0xffb442,emissiveIntensity:.025});
 function add(geom,mat,pos,parent=root,name='',shadow=true){const m=new T.Mesh(geom,mat);if(pos)m.position.set(...pos);m.name=name;m.castShadow=shadow;m.receiveShadow=true;parent.add(m);return m;}
 function lathe(profile,mat,pos,parent,name){return add(new T.LatheGeometry(profile.map(v=>new T.Vector2(...v)),96),mat,pos,parent,name)}
 function cyl(r,h,mat,pos,parent=root,name=''){return add(new T.CylinderGeometry(r,r,h,56),mat,pos,parent,name)}
 function capsuleBetween(a,b,r,mat,name){const A=new T.Vector3(...a),B=new T.Vector3(...b),d=B.clone().sub(A);const m=add(new T.CapsuleGeometry(r,Math.max(.002,d.length()-2*r),10,32),mat,A.clone().add(B).multiplyScalar(.5).toArray(),root,name);m.quaternion.setFromUnitVectors(new T.Vector3(0,1,0),d.normalize());return m}
 function bolt(center,r=.034){const [x,y,z]=center;const v=cyl(r,.012,silver,[x,y,z],root,'Pivot bolt');v.rotation.x=Math.PI/2;const slot=add(new T.BoxGeometry(r*.92,.004,.008),rubber,[x,y,z+(z>0?.007:-.007)],root,'Machined screw slot');slot.rotation.z=Math.PI/7;}
 // ceramic base with continuous rolled edge and inset foot
 lathe([[0,.035],[.43,.035],[.61,.045],[.665,.07],[.693,.105],[.701,.135],[.697,.165],[.678,.193],[.645,.218],[.58,.234],[.27,.234],[0,.234]],ceramic,[0,0,0],root,'Rounded ceramic pedestal');
 lathe([[0,.018],[.52,.018],[.575,.024],[.582,.03],[.57,.044],[0,.044]],rubber,[0,0,0],root,'Hidden rubber foot');
 // retaining sleeve and small tactile power dial
 lathe([[0,.005],[.14,.005],[.17,.025],[.16,.08],[.125,.11],[0,.11]],satin,[.33,.229,0],root,'Anodized stem collar');
 const dial=cyl(.047,.025,silver,[-.34,.239,.22],root,'Power dial');
 const indicator=add(new T.TorusGeometry(.014,.0019,8,32),white,[-.34,.254,.22],root,'Power dial marking');indicator.rotation.x=-Math.PI/2;
 // angled support with sculpted powder coat, twin hinge plates
 capsuleBetween([.33,.32,0],[.36,1.51,0],.097,ivory,'Upright powder coated arm');
 const upperArm=capsuleBetween([.36,1.53,0],[-.21,1.96,0],.091,ivory,'Pivoting upper arm');
 function pivot(x,y,r){
  const a=cyl(r,.22,satin,[x,y,0],root,'Brushed hinge housing');a.rotation.x=Math.PI/2;
  for (const z of [-.119,.119]){const c=cyl(r*.78,.013,silver,[x,y,z],root,'Hinge end cap');c.rotation.x=Math.PI/2;bolt([x,y,z+(z>0?.01:-.01)],r*.25)}
 }
 pivot(.36,1.53,.145);const capStart=root.children.length;pivot(-.21,1.96,.115);const distalParts=root.children.slice(capStart);
 // pan/tilt stem to broad spun shade, tilt toward work area
 const shade=new T.Group();shade.position.set(-.39,1.93,0);shade.rotation.set(.19,0,-.20);root.add(shade);shade.name='Bell head';
 const neck=lathe([[0,0],[.087,0],[.099,.024],[.10,.14],[.085,.17],[0,.17]],satin,[0,.33,0],shade,'Shade collar');
 const profile=[[.02,.39],[.085,.39],[.134,.382],[.19,.362],[.24,.33],[.31,.278],[.38,.208],[.44,.133],[.485,.053],[.52,-.035],[.54,-.113],[.54,-.143],[.533,-.163],[.515,-.172],[.497,-.163],[.492,-.148],[.496,-.123],[.476,-.036],[.44,.041],[.392,.118],[.336,.186],[.262,.24],[.19,.284],[.117,.317],[.02,.322],[0,.322],[0,.39]];
 const head=lathe(profile,ivory,[0,0,0],shade,'Spun double-wall ceramic bell');
 // fine bright rim, no harsh gold/polished plastic
 const rim=add(new T.TorusGeometry(.514,.010,10,96),satin,[0,-.158,0],shade,'Fine anodized shade lip');rim.rotation.x=Math.PI/2;
 // Derive the luminous aperture from the actual bell mesh and toroidal rim.
 // The lower-profile band spans the inner rolled lip, not the bulb or outer shell.
 const profilePoints=head.geometry.parameters.points;
 const lowY=Math.min(...profilePoints.map(v=>v.y));
 const bead=rim.geometry.parameters;
 const lowerBand=profilePoints.filter(v=>v.y<=lowY+2*bead.tube+1e-6);
 const aperture={radius:Math.min(bead.radius-bead.tube,...lowerBand.map(v=>v.x)),
    y:Math.min(lowY,rim.position.y-bead.tube)-.003};
 
 // V13.1: a real seated glass neck, stepped socket and fine retaining lip.
 // The top flange inserts into the inner ceramic ceiling (0.317–0.322), not through the outer shade.
 const socketBody=lathe([[0,.327],[.066,.327],[.082,.319],[.092,.298],[.092,.215],[.105,.199],[.107,.142],[.097,.132],[.097,.086],[.089,.078],[.070,.078],[.070,.109],[.055,.117],[0,.117]],inner,[0,0,0],shade,'Recessed ceramic lamp socket body');
 const ferrule=lathe([[.089,.16],[.104,.16],[.111,.151],[.113,.070],[.108,.058],[.097,.052],[.083,.052],[.077,.058],[.077,.069],[.089,.072],[.089,.16]],satin,[0,0,0],shade,'Brushed socket ferrule and retaining lip');
 const neckGlass=new T.MeshPhysicalMaterial({color:0xeeddb7,roughness:.31,metalness:0,clearcoat:.40,clearcoatRoughness:.17});
 const glassNeck=lathe([[0,.105],[.058,.105],[.073,.093],[.075,.035],[.078,.015],[.084,-.008],[.103,-.030],[.122,-.050],[.128,-.068],[0,-.068]],neckGlass,[0,.038,0],shade,'Continuous frosted glass bulb neck');
 // Rolled lip is seated around the glass neck, below the satin barrel.
 const socketLip=add(new T.TorusGeometry(.098,.007,10,64),silver,[0,.060,0],shade,'Fine machined socket rim');socketLip.rotation.x=Math.PI/2;
 // bulb is a real volumetric shape, visible below shade, with a softly frosted dielectric outer skin
 const globe=add(new T.SphereGeometry(1,64,40),core,[0,-.169,0],shade,'Frosted bulb luminous core',false);globe.scale.set(.222,.211,.222);
 const shell=add(new T.SphereGeometry(1,64,40),glass,[0,-.169,0],shade,'Bulb glass dielectric envelope',false);shell.scale.set(.229,.218,.229);
 const light=new T.PointLight(0xffb452,1,3.8,2);light.position.set(0,-.30,.035);shade.add(light);light.name='Bulb physical point light';
 const upperRig=new T.Group();upperRig.name='Upper arm hinge rig';upperRig.position.set(.36,1.53,0);root.add(upperRig);root.updateMatrixWorld(true);
 upperRig.attach(upperArm);for(const part of distalParts)upperRig.attach(part);upperRig.attach(shade);root.updateMatrixWorld(true);
 const shadeBase=shade.rotation.clone();const p=light.getWorldPosition(new T.Vector3());return {root,core,glass,light,shade,shadeBase,upperRig,lightPosition:p,aperture,surfaces:{ivory,ceramic,silver,satin,rubber,inner,head}};
}
function texture(mode){
 const c=document.createElement('canvas');c.width=c.height=256;const g=c.getContext('2d');const q=g.createRadialGradient(128,128,0,128,128,128);
 if(mode==='contact'){q.addColorStop(0,'rgba(38,32,27,.32)');q.addColorStop(.38,'rgba(38,32,27,.23)');q.addColorStop(.69,'rgba(38,32,27,.075)');q.addColorStop(1,'rgba(38,32,27,0)')}
 else if(mode==='pool'){q.addColorStop(0,'rgba(255,255,255,.59)');q.addColorStop(.36,'rgba(255,255,255,.40)');q.addColorStop(.75,'rgba(255,255,255,.17)');q.addColorStop(1,'rgba(255,255,255,0)')}
 else{q.addColorStop(0,'rgba(255,255,255,.23)');q.addColorStop(.36,'rgba(255,255,255,.13)');q.addColorStop(1,'rgba(255,255,255,0)')}
 g.fillStyle=q;g.fillRect(0,0,256,256);const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;return t;
}
function studioEnvironment(renderer){
 const s=new T.Scene();s.background=new T.Color(0xbec1c3);
 function panel(color,pos,scale){const m=new T.Mesh(new T.PlaneGeometry(...scale),new T.MeshBasicMaterial({color,side:T.DoubleSide}));m.position.set(...pos);m.lookAt(0,0,0);s.add(m)}
 panel(0xffffff,[-3,3,4],[4.6,5]);panel(0xf2f4f7,[4,2,1],[2.2,5]);panel(0xffffff,[0,5,0],[4,4]);panel(0xe3e5e5,[.4,2,-4],[3.4,4]);panel(0x888782,[-4,-1,-3],[4,4]);
 const gen=new T.PMREMGenerator(renderer);gen.compileCubemapShader();const target=gen.fromScene(s,.08,.1,20);gen.dispose();s.traverse(o=>{if(o.geometry)o.geometry.dispose();if(o.material)o.material.dispose()});return target;
}
function createInstance(el,options={}){
 let renderer;try{renderer=new T.WebGLRenderer({antialias:true,alpha:true,powerPreference:'low-power',preserveDrawingBuffer:true});}catch(e){const status=document.createElement('div');status.textContent='此设备暂不支持 3D 显示';status.style.cssText='font:14px system-ui;color:#757575;text-align:center;padding:30px 0';el.replaceChildren(status);return null}
 renderer.setPixelRatio(Math.min(window.devicePixelRatio||1,1.65));renderer.setClearColor(0xfafafa,0);renderer.outputColorSpace=T.SRGBColorSpace;renderer.toneMapping=T.ACESFilmicToneMapping;renderer.toneMappingExposure=.96;renderer.shadowMap.enabled=true;renderer.shadowMap.type=T.PCFSoftShadowMap;
 const scene=new T.Scene();let envTarget=studioEnvironment(renderer);scene.environment=envTarget.texture;
 const camera=new T.PerspectiveCamera(31,1,.05,30);const target=new T.Vector3(-.045,1.13,0);
 const lamp=createLamp();const group=new T.Group();group.add(lamp.root);scene.add(group);
 // Lightweight single-mesh participating-medium approximation. Lamp-local axis points
 // directly out of the annular shade opening. Opaque scene geometry writes depth first.
 // Ray-facing factor approximates the soft integrated path through diffuse haze.
 const beamColor0=new T.Color(0xb7c7d1),beamColor1=new T.Color(0xf7ab39),beamTint=new T.Color();
 const beamOrigin=new T.Vector3(),beamDirection=new T.Vector3();
 const beamMaterial=new T.ShaderMaterial({
  transparent:true,depthTest:true,depthWrite:false,side:T.FrontSide,forceSinglePass:true,
  uniforms:{tint:{value:beamTint},strength:{value:0}},
  vertexShader:`
   varying vec3 pointWorld; varying vec3 viewNormal; varying vec3 viewPoint; varying float axial;
   void main(){vec4 p=modelViewMatrix*vec4(position,1.);pointWorld=(modelMatrix*vec4(position,1.)).xyz;viewPoint=p.xyz;viewNormal=normalize(normalMatrix*normal);axial=1.-uv.y;gl_Position=projectionMatrix*p;}
  `,
  fragmentShader:`
   uniform vec3 tint;uniform float strength;
   varying vec3 pointWorld; varying vec3 viewNormal; varying vec3 viewPoint; varying float axial;
   void main(){
    if(pointWorld.y<=.008)discard;
    float facing=abs(dot(normalize(viewNormal),normalize(-viewPoint)));
    // Broad veil plus softly concentrated inner scattering, one transparent draw.
    float veil=pow(smoothstep(.012,.98,facing),1.62);
    float core=pow(smoothstep(.20,1.,facing),3.1);
    float path=.65*veil+.35*core;
    float start=smoothstep(.002,.105,axial);
    float end=1.-smoothstep(.39,.99,axial);
    float floorFade=smoothstep(.008,.24,pointWorld.y);
    float opacity=strength*path*start*end*floorFade;
    if(opacity<.0009)discard;
    gl_FragColor=vec4(tint*(1.-.09*core),opacity);
    #include <tonemapping_fragment>
    #include <colorspace_fragment>
   }
  `
 });
 // Starts just below the shade lip, taper widens toward floor. The fragment plane
 // clips every direction at floor height even when the head rotates or jumps.
 const beamLength=2.5,beamRadius=lamp.aperture.radius*.996;
 const beam=new T.Mesh(new T.CylinderGeometry(beamRadius,1.13,beamLength,48,1,true),beamMaterial);
 beam.position.set(0,lamp.aperture.y-beamLength*.5,0);beam.renderOrder=5;beam.visible=false;beam.name='Soft volumetric light';beam.raycast=()=>{};lamp.shade.add(beam);
 
 // physically shaded backdrop and contact/pool decal supplement true point-light bounce
 const shadow=new T.Mesh(new T.PlaneGeometry(200,200),new T.ShadowMaterial({color:0x423e39,opacity:.10}));shadow.rotation.x=-Math.PI/2;shadow.position.y=.001;shadow.receiveShadow=true;scene.add(shadow);
 const contact=new T.Mesh(new T.PlaneGeometry(1.84,1.55),new T.MeshBasicMaterial({map:texture('contact'),transparent:true,depthWrite:false,toneMapped:false}));contact.rotation.x=-Math.PI/2;contact.position.set(0,.005,.02);scene.add(contact);
 const pool=new T.Mesh(new T.PlaneGeometry(2.85,2.25),new T.MeshBasicMaterial({map:texture('pool'),transparent:true,depthWrite:false,toneMapped:false,opacity:0}));pool.rotation.x=-Math.PI/2;pool.position.set(-.58,.009,.02);scene.add(pool);
 const halo=new T.Sprite(new T.SpriteMaterial({map:texture('halo'),transparent:true,depthWrite:false,toneMapped:false,opacity:0}));halo.position.copy(lamp.lightPosition).add(new T.Vector3(0,.08,.12));halo.scale.set(1.06,1.06,1);scene.add(halo);
 const hemi=new T.HemisphereLight(0xffffff,0xa6a19b,.88);scene.add(hemi);
 const key=new T.DirectionalLight(0xffffff,2.1);key.position.set(-2.8,7.8,3.0);key.target.position.set(0,.8,0);key.castShadow=true;key.shadow.mapSize.set(512,512);key.shadow.camera.left=-3;key.shadow.camera.right=3;key.shadow.camera.top=3.2;key.shadow.camera.bottom=-3.2;key.shadow.normalBias=.022;key.shadow.radius=3;scene.add(key,key.target);
 const fill=new T.DirectionalLight(0xf0f3f7,.90);fill.position.set(4,3,-2);scene.add(fill);
 let yaw=-2.34,pitch=-.035,goalYaw=yaw,goalPitch=pitch,brightness=appearanceBrightness(),want=brightness,warmth=appearanceWarmth(),warmWant=warmth,enhancedWant=state.enhanced,continuousWant=state.continuous,raf=0,last=0,drag=null,disposed=false,contextLost=false,restorePending=false,restoreCount=0;
 const reducedMotion=typeof matchMedia==='function'&&matchMedia('(prefers-reduced-motion: reduce)').matches;
 let entrance=false,pendingEntrance=options.entrance!==false&&!state.entrancePlayed&&!reducedMotion;
 let elapsed=0,duration=state.entranceRare?3.72:2.46;
 let modeGoal=state.mode==='manual'?1:0,modeMix=entrance?0:modeGoal,modeFrom=modeMix,modeTime=modeMix===modeGoal?.58:0;
 const modeMoving=()=>Math.abs(modeMix-modeGoal)>.0001;
 const modeInstant=()=>typeof matchMedia==='function'&&matchMedia('(prefers-reduced-motion: reduce)').matches;
 function updateMode(dt){if(modeInstant()){modeMix=modeGoal;modeTime=.58;return}if(modeMoving()){modeTime=Math.min(.58,modeTime+dt);const p=modeTime/.58;modeMix=modeFrom+(modeGoal-modeFrom)*p*p*(3-2*p);if(modeTime>=.58)modeMix=modeGoal}}
 const cEnhanced=new T.Color(0xff7100);
 const cWarm0=new T.Color(0xf9faf3),cWarm1=new T.Color(0xffce6f),cEmit0=new T.Color(0xf2f8ff),cEmit1=new T.Color(0xffa532),cLight0=new T.Color(0xfffaf0),cLight1=new T.Color(0xffb448),cGlow0=new T.Color(0xe6e6db),cGlow1=new T.Color(0xffc46a),cGlass0=new T.Color(0xf6f7ef),cGlass1=new T.Color(0xffcd72);
 const cMix=new T.Color();

 const smooth=(x)=>{x=clamp(x,0,1);return x*x*(3-2*x)};
 // Rigid, articulated character performance with two physical arcs.
 const poses=[
  // time, body lean, arm fold, head turn
  [0,.012,.03,.00],[.17,.016,.04,-.09],[.33,-.05,.24,.12],
  [.45,-.115,-.11,-.16],[.66,-.09,-.18,-.11],[.91,-.035,.06,.05],
  [1.03,-.07,.11,.10],[1.13,.055,.28,.19],[1.23,-.085,-.10,-.13],
  [1.43,-.045,-.14,-.08],[1.64,-.035,.09,.08],
  [1.75,.05,.19,.16],[1.90,-.035,-.11,-.13],[2.09,.015,.07,.075],
  [2.27,-.007,-.027,-.027],[2.46,0,0,0]
 ];
 function curve(t,index){t=clamp(t,0,duration);for(let i=0;i<poses.length-1;i++){const a=poses[i],b=poses[i+1];if(t<=b[0]){const p=smooth((t-a[0])/(b[0]-a[0]));return a[index]*(1-p)+b[index]*p}}return 0}
 function entrancePose(t){
   if(state.entranceRare){
     // The whole rigid character approaches perspective, the shade leads the curious glance.
     // A small retreat and two unequal hops bring every transform back to the original centre.
     t=clamp(t,0,duration);
     const p=phase(t/duration,[[0,-.98,0,.08,-.04,-.08,0],[.065,-1.01,0,.14,.11,.14,-.06],[.16,-.64,.34,-.06,-.12,-.23,-.21],[.25,-.54,.43,-.09,-.13,-.24,-.24],[.32,-.54,.43,-.085,-.12,-.23,.19],[.38,-.54,.43,-.085,-.12,-.23,.21],[.49,-.54,.43,-.07,-.09,-.17,-.14],[.52,-.54,.42,-.06,-.07,-.11,-.04],[.60,-.73,.15,.045,.13,.13,.02],[.66,-.94,0,.10,.21,.22,.06],[.80,-.53,0,-.07,-.10,-.10,-.07],[.84,-.53,0,.075,.16,.17,.04],[.94,0,0,-.045,-.055,-.08,0],[.975,0,0,.018,.027,.034,0],[1,0,0,0,0,0,0]]);
     const [x,z,lean,fold,nod,turn]=p;let h=0;for(const [start,end,peak] of [[.66,.80,.17],[.84,.94,.11]])if(t/duration>start&&t/duration<end){const u=(t/duration-start)/(end-start);h=peak*4*u*(1-u)}
     group.position.set(x,h+.692*Math.abs(Math.sin(lean)),z);group.scale.set(1,1,1);group.rotation.z=lean;
     lamp.upperRig.rotation.z=fold;lamp.upperRig.rotation.y=turn*.76;
     lamp.shade.rotation.x=lamp.shadeBase.x+nod*.82;lamp.shade.rotation.z=lamp.shadeBase.z+nod*.78;lamp.shade.rotation.y=lamp.shadeBase.y+turn*.44;
     group.updateMatrixWorld(true);const lp=lamp.light.getWorldPosition(new T.Vector3());pool.position.x=lp.x-.13;pool.position.z=lp.z;
     contact.position.x=x;contact.position.z=z;contact.material.opacity=1-.78*clamp(h/.47,0,1);contact.scale.setScalar(1+.35*h);halo.position.copy(lp).add(new T.Vector3(0,.08,.12));
     return
   }
   t=clamp(t,0,duration);let x=-1.55,h=0,p=0;
   if(t<.33){x=-1.55+.035*smooth(t/.33)}
   else if(t<.45){x=-1.515-.035*smooth((t-.33)/.12)}
   else if(t<1.03){p=(t-.45)/.58;x=-1.55+.94*p;h=.47*4*p*(1-p)}
   else if(t<1.23){p=(t-1.03)/.20;x=-.61+.035*smooth(p)}
   else if(t<1.64){p=(t-1.23)/.41;x=-.575+.575*p;h=.25*4*p*(1-p)}
   else{x=0;h=0}
   const lean=curve(t,1),fold=curve(t,2),lag=curve(Math.max(0,t-.075),3)*(t>2.27?1-smooth((t-2.27)/.19):1);
   let edgeLift=.692*Math.abs(Math.sin(lean));
   group.position.set(x,h+edgeLift,0);group.scale.set(1,1,1);group.rotation.z=lean;
   lamp.upperRig.rotation.z=fold;
   lamp.shade.rotation.x=lamp.shadeBase.x+lag*.67;
   lamp.shade.rotation.z=lamp.shadeBase.z+lag*.83;
   group.updateMatrixWorld(true);
   const lightP=lamp.light.getWorldPosition(new T.Vector3());
   pool.position.x=lightP.x-.13;pool.position.z=lightP.z;
   pool.material.opacity=brightness*.87*(1-.60*clamp(h/.47,0,1));
   contact.position.z=0;contact.position.x=x;contact.material.opacity=1-.78*clamp(h/.47,0,1);contact.scale.setScalar(1+.35*h);
   halo.position.copy(lightP).add(new T.Vector3(0,.08,.12));
 }
 function cancelEntrance(){if(!entrance)return;entrance=false;elapsed=duration;entrancePose(duration)}
 // V18: modest original character responses, independent of measured light and camera orientation.
 // Vec4 = rigid lean, elbow fold, shade nod, jump height. All settle exactly at zero.
 const neutral=[0,0,0,0,0];let reaction=null,pose=neutral.slice(),reactionSerial=0,tapTimer=0,longTimer=0,pendingTap=null;
 const motionAllowed=()=>!state.paused&&!disposed&&!contextLost&&!document.hidden&&!(typeof matchMedia==='function'&&matchMedia('(prefers-reduced-motion: reduce)').matches);
 const copyPose=()=>pose.slice();const mixPose=(a,b,p)=>a.map((x,i)=>x+(b[i]-x)*p);
 function applyReaction(p){
   pose=p;const [lean,fold,nod,jump,turn]=p;const edgeLift=.692*Math.abs(Math.sin(lean));
   group.position.set(0,jump+edgeLift,0);group.rotation.z=lean;group.scale.set(1,1,1);
   lamp.upperRig.rotation.z=.34*modeMix+fold;lamp.upperRig.rotation.y=turn*.76;
   lamp.shade.rotation.x=lamp.shadeBase.x+.09*modeMix+nod*.82;
   lamp.shade.rotation.z=lamp.shadeBase.z+.05*modeMix+nod*.78;lamp.shade.rotation.y=lamp.shadeBase.y+turn*.44;
   group.updateMatrixWorld(true);const lp=lamp.light.getWorldPosition(new T.Vector3());
   pool.position.x=lp.x-.13;pool.position.z=lp.z;pool.material.opacity=brightness*.87*(1-.30*clamp(jump/.15,0,1));
   contact.position.x=0;contact.material.opacity=1-.65*clamp(jump/.15,0,1);contact.scale.setScalar(1+.30*jump);
   halo.position.copy(lp).add(new T.Vector3(0,.08,.12));
 }
 function clearReaction(){
   if(reaction||pose.some(x=>Math.abs(x)>1e-8)){reaction=null;if(!entrance)applyReaction(neutral.slice());}
   reaction=null;canvas.dataset.reaction='idle';
 }
 function clearTap(){if(tapTimer)clearTimeout(tapTimer);tapTimer=0;pendingTap=null}
 function clearLong(){if(longTimer)clearTimeout(longTimer);longTimer=0}
 function setReaction(kind){
   if(!motionAllowed()||entrance||idleState!=='awake')return false;
   const times={tap:1.12,double:1.52,hold:1.18,brightness:.68,release:1.36,curious:1.12};if(!(kind in times))return false;
   reaction={kind,elapsed:0,duration:times[kind],from:copyPose()};canvas.dataset.reaction=kind;
   if(kind!=='release')canvas.dataset.reactionSerial=String(++reactionSerial);
   startEmotion(kind);last=0;schedule();return true;
 }
 function releaseHold(){if(reaction&&reaction.kind==='hold'){if(!setReaction('release'))clearReaction();}}
 // Poses are eased through expressive anticipation, action and damped follow-through.
 function phase(t,keys){for(let i=0;i<keys.length-1;i++){const a=keys[i],b=keys[i+1];if(t<=b[0])return mixPose(a.slice(1),b.slice(1),smooth((t-a[0])/(b[0]-a[0])))}return keys[keys.length-1].slice(1)}
 function reactionFrame(dt){
   if(!reaction)return;const r=reaction;r.elapsed=Math.min(r.duration,r.elapsed+dt);const t=r.elapsed/r.duration;let p;
   // Character foley follows actual rendered animation beats, deduplicated per reaction.
   const foley={tap:[[.04,'lamp_nod']],double:[[.12,'lamp_spring'],[.53,'lamp_land'],[.57,'lamp_spring'],[.84,'lamp_land']],hold:[[.08,'lamp_shy']],release:[[.23,'lamp_release']],curious:[[.08,'lamp_curious']]};
   const cues=foley[r.kind]||[];r.foleyAt=r.foleyAt||0;
   while(r.foleyAt<cues.length&&t>=cues[r.foleyAt][0]){
     const id=cues[r.foleyAt++][1];window.dispatchEvent(new CustomEvent('duo-lamp-foley',{detail:{id}}));
   }
   // Beat scores: head spots its target before the hinged arm follows. At every interruption
   // channel zero is the current pose, not the default stance. No actual brightness commands.
   const score={
     tap:[[.13,-.012,0,-.15,0,-.27],[.29,-.045,-.09,-.22,0,-.33],[.39,-.045,-.09,-.22,0,-.33],[.59,.087,.22,.36,0,-.10],[.77,-.034,-.058,-.12,0,.085],[1,...neutral]],
     double:[[.10,-.045,-.07,-.17,0,-.19],[.23,.10,.27,.32,0,.12],[.37,-.106,-.16,-.30,0,-.17],[.53,.115,.30,.33,0,.16],[.62,.095,.175,.19,0,.12],[.73,-.065,-.12,-.24,0,-.13],[.84,.081,.17,.22,0,.08],[.93,-.016,-.045,-.06,0,-.015],[1,...neutral]],
     hold:[[.14,-.068,-.065,-.25,0,-.26],[.28,-.04,.025,-.09,0,-.16],[.57,.078,.29,.44,0,.63],[.72,.078,.29,.44,0,.63],[.89,.060,.26,.19,0,.26],[1,.066,.275,.31,0,.45]],
     release:[[.10,...r.from],[.25,r.from[0]*.75,r.from[1]*.78,-.08,0,r.from[4]*.55],[.43,-.058,-.075,-.25,0,-.38],[.53,-.058,-.075,-.25,0,-.38],[.73,.058,.115,.18,0,.10],[.87,-.025,-.04,-.075,0,-.055],[1,...neutral]],
     curious:[[.15,-.025,-.015,-.14,0,-.43],[.35,-.063,-.09,-.25,0,-.43],[.47,-.063,-.09,-.25,0,-.43],[.69,.06,.15,.21,0,.32],[.85,.018,.05,.04,0,.16],[1,...neutral]],
     brightness:[[.20,-.025,.025,-.11,0,-.04],[.43,.035,.09,.23,0,.04],[.61,-.017,-.026,-.08,0,-.025],[.79,.014,.044,.105,0,.018],[1,...neutral]]
   };
   const keys=[[0,...r.from],...(score[r.kind]||score.brightness)];
   p=phase(t,keys);
   // Time warp vanishes at both endpoints: the head leads gaze, the elbow carries weight.
   const wave=Math.sin(Math.PI*t);
   p[1]=phase(Math.max(0,t-.030*wave),keys)[1];
   p[4]=phase(Math.min(1,t+.048*wave),keys)[4];
   if(r.kind==='double'){
      for(const [start,end,height] of [[.23,.53,.34],[.62,.84,.18]]){
        if(t>start&&t<end){const u=(t-start)/(end-start);p[3]=height*4*u*(1-u);}
      }
   }
   applyReaction(p);
   if(t>=1&&r.kind!=='hold'){applyReaction(neutral.slice());reaction=null;canvas.dataset.reaction='idle';}
 }
 const reactionMoving=()=>reaction&&reaction.elapsed<reaction.duration;
 function cancelPointer(){
   clearLong();clearTap();
   if(drag){const id=drag.id;drag=null;try{if(canvas.hasPointerCapture(id))canvas.releasePointerCapture(id)}catch(_){}}
   canvas.style.cursor='grab';clearReaction();emptyEmotion();
 }
 function react(kind){if(kind!=='brightness'||!(state.mode==='manual'?state.brightness!=null:state.lux!=null)||drag)return false;noteActivity();return setReaction('brightness')}
 // V22 emotion layer is strictly visual, independent of appearance/hardware state.
 let colorPlay=null,emoMix=0,emoHue=new T.Color(0xffc24c),emotionName='neutral';
 const hue={happy:new T.Color(0xffc13f),excited:new T.Color(0xff996a),shy:new T.Color(0xff4966),curious:new T.Color(0xa190ff),satisfied:new T.Color(0xffc977),sleep:new T.Color(0xff984c)};
 function emptyEmotion(){colorPlay=null;emoMix=0;emotionName='neutral';canvas.dataset.emotion='neutral';canvas.dataset.emotionMix='0'}
 function startEmotion(kind){
   if(!state.emotionEnabled||!motionAllowed()){emptyEmotion();return}
   const map={tap:['happy',1.25],double:['excited',1.56],hold:['curious',.86],brightness:['satisfied',.90],curious:['curious',1.02]};
   if(kind==='release'){if(emoMix>0)colorPlay={kind:'release',time:0,duration:1.36,from:emoMix,color:emoHue.clone()};return}
   if(!(kind in map))return;const [name,duration]=map[kind];
   colorPlay={kind,time:0,duration,from:emoMix,color:emoHue.clone(),name,target:hue[name]};
   emotionName=name;canvas.dataset.emotion=name;
 }
 function updateEmotion(dt){
   if(!state.emotionEnabled||!motionAllowed()){if(colorPlay||emoMix)emptyEmotion();return}
   if(!colorPlay)return;const r=colorPlay;r.time=Math.min(r.duration,r.time+dt);const t=r.time/r.duration;
   if(r.kind==='release'){const turn=smooth(clamp((t-.10)/.38,0,1));emoHue.copy(r.color).lerp(hue.happy,turn);emoMix=r.from*(1-smooth(clamp((t-.23)/.77,0,1)));emotionName=t<.18?'shy':'happy';}
   else if(r.kind==='hold'){
     // Start lavender-curious, then blend into an unmistakable rose-red blush.
     emoHue.copy(hue.curious).lerp(hue.shy,smooth(clamp((t-.28)/.50,0,1)));emoMix=.85*smooth(t/.22);
     emotionName=t<.38?'curious':'shy';
   }else{
     emoHue.copy(r.color).lerp(r.target,smooth(clamp(t/.20,0,1)));
     const attack=smooth(clamp(t/.16,0,1)),fall=1-smooth(clamp((t-.60)/.40,0,1));
     emoMix=(r.from+( .86-r.from)*attack)*fall;emotionName=r.name;
   }
   if(t>=1&&r.kind!=='hold')emptyEmotion();
   canvas.dataset.emotion=emotionName;canvas.dataset.emotionMix=String(emoMix.toFixed(4));
 }
 const emotionMoving=()=>colorPlay&&colorPlay.time<colorPlay.duration;
 // Default 45 seconds of foreground visible user inactivity; optional short local QA delay.
 
 let idleTimer=0,idleState='awake',sleepTime=0,sleepPose=neutral.slice(),sleepFrom=neutral.slice(),sleepBlend=0,sleepBlendFrom=0,wakeTime=0;
 function stopIdleTimer(){if(idleTimer)clearTimeout(idleTimer);idleTimer=0}
 function canIdle(){return state.idleEnabled&&motionAllowed()}
 function armIdle(){stopIdleTimer();if(!canIdle()||idleState!=='awake')return;
   const deadline=state.lastActivity+state.idleDelay;
   idleTimer=setTimeout(()=>{
     idleTimer=0;if(!canIdle()||idleState!=='awake')return;
     if(drag||reaction||entrance){idleTimer=setTimeout(armIdle,1000);return}
     clearTap();clearLong();emptyEmotion();sleepTime=0;sleepPose=neutral.slice();sleepBlend=0;idleState='dozing';canvas.dataset.sleepState=idleState;last=0;schedule()
   },Math.max(0,deadline-performance.now()))
 }
 function resetSleep(){stopIdleTimer();if(idleState!=='awake'&&!entrance)applyReaction(neutral.slice());idleState='awake';sleepPose=neutral.slice();sleepBlend=0;canvas.dataset.sleepState=idleState}
 function wakeIdle(){if(idleState==='awake')return false;if(!motionAllowed()){resetSleep();return true}
   if(idleState!=='waking'){idleState='waking';wakeTime=0;sleepFrom=sleepPose.slice();sleepBlendFrom=sleepBlend;canvas.dataset.sleepState=idleState;last=0;schedule()}return true
 }
 function noteActivity(){
   if(disposed||document.hidden)return false;
   const now=performance.now(),was=idleState!=='awake';if(now-state.lastActivity>300||was)state.idleDelay=sampleIdleDelay();state.lastActivity=now;canvas.dataset.idleDelay=String(Math.round(state.idleDelay));if(state.paused)return false;if(was)wakeIdle();if(idleState==='awake')armIdle();return was;
 }
 // Android Host reports only a trusted foreground user timestamp, not status/render events.
 function noteHostActivity(ageMs=0){if(disposed||typeof ageMs!=='number'||!Number.isFinite(ageMs)||ageMs<0||ageMs>86400000)return false;const at=performance.now()-ageMs;if(at<=state.lastActivity)return false;const was=idleState!=='awake';if(at-state.lastActivity>300||was)state.idleDelay=sampleIdleDelay();state.lastActivity=at;canvas.dataset.idleDelay=String(Math.round(state.idleDelay));if(state.paused||document.hidden)return false;if(was)wakeIdle();if(idleState==='awake')armIdle();return was}
 function idleFrame(dt){
   if(idleState==='dozing'){
     sleepTime=Math.min(3.10,sleepTime+dt);const t=sleepTime/3.10;
     // Drowsy, two slow nods with small recovery, then a clearly collapsed resting posture.
     sleepPose=phase(t,[[0,...neutral],[.12,-.035,-.065,-.10,0,.32],[.25,.035,.10,.23,0,-.20],[.34,-.025,.035,-.08,0,.54],[.43,.040,.15,.29,0,.60],[.53,.025,.13,.23,0,.62],[.65,.065,.24,.45,0,.77],[.72,.048,.21,.30,0,.74],[.85,.082,.31,.50,0,.90],[1,.082,.31,.50,0,.90]]);
     sleepBlend=smooth(t);if(sleepTime>=3.10){idleState='asleep';sleepBlend=1;canvas.dataset.sleepState=idleState}
   }else if(idleState==='waking'){
     wakeTime=Math.min(1.22,wakeTime+dt);const t=wakeTime/1.22;
     sleepPose=phase(t,[[0,...sleepFrom],[.16,...sleepFrom],[.40,-.060,-.095,-.26,0,.30],[.55,-.045,-.075,-.20,0,-.26],[.76,.042,.06,.12,0,-.10],[.90,-.013,-.019,-.036,0,.02],[1,...neutral]]);
     sleepBlend=sleepBlendFrom*(1-smooth(t));
     if(wakeTime>=1.22){idleState='awake';sleepPose=neutral.slice();sleepBlend=0;canvas.dataset.sleepState=idleState;armIdle()}
   }
   if(idleState!=='awake')applyReaction(sleepPose);else applyReaction(neutral.slice());
 }
 const idleMoving=()=>idleState==='dozing'||idleState==='waking';
 function setEmotionEnabled(enabled){if(!enabled)emptyEmotion();schedule()}
 function setIdleEnabled(enabled){if(!enabled){stopIdleTimer();wakeIdle()}else armIdle();schedule()}


 const canvas=renderer.domElement;canvas.style.cssText='display:block;width:100%;height:100%;touch-action:none;user-select:none;-webkit-user-select:none;-webkit-touch-callout:none;outline:none;cursor:grab';canvas.tabIndex=0;canvas.setAttribute('role','img');canvas.setAttribute('aria-label','三维台灯。轻点点头，双击小跳，长按探头，拖动或方向键旋转。');canvas.dataset.entranceKind=state.entranceRare?'rare':'normal';canvas.dataset.reaction='idle';canvas.dataset.reactionSerial='0';canvas.dataset.sleepState='awake';canvas.dataset.emotion='neutral';canvas.dataset.emotionMix='0';canvas.dataset.idleDelay=String(Math.round(state.idleDelay));
 el.replaceChildren(canvas);el.style.position=el.style.position||'relative';let width=0,height=0,viewportRetry=0,viewportTimer=0;
 // keep accessible status separate; no ordinary labels repeated by app integration
 const stat=document.createElement('span');stat.style.cssText='position:absolute;left:0;bottom:5px;width:100%;text-align:center;font:12px system-ui;color:#777;background:transparent;pointer-events:none';stat.setAttribute('role','status');el.appendChild(stat);
 // V50: anticipation, head-led lens move, asymmetric gaze, retreat and weight settling.
// Compose camera around the continuously tracked target, never slerp aim into empty space.
const peekEye=new T.Vector3(),peekAim=new T.Vector3(),peekUp=new T.Vector3(),peekWorldQ=new T.Quaternion(),upY=new T.Vector3(0,1,0);
const peekDir=new T.Vector3(),baseDir=new T.Vector3(),trackAim=new T.Vector3(),viewUp=new T.Vector3();
const stageParts=[shadow,contact,pool,halo];
const outsideBell=[];lamp.root.traverse(o=>{if(!o.isMesh)return;let a=o;while(a&&a!==lamp.shade)a=a.parent;if(!a)outsideBell.push(o)});
let lastGate=false;
function cameraPose(){
 const hopReserve=!entrance&&reaction&&reaction.kind==='double'?.53*Math.sin(Math.PI*reaction.elapsed/reaction.duration)**2:0;
 const r=5.65+(entrance?1.36*(1-smooth((elapsed-1.67)/.79)):0)+hopReserve;
 camera.position.set(target.x+r*Math.cos(pitch)*Math.sin(yaw),target.y+r*Math.sin(pitch),r*Math.cos(pitch)*Math.cos(yaw));
 // Normal hops only: share a little vertical camera travel, without altering lamp or rare-entry choreography.
 const lift=entrance&&!state.entranceRare?Math.min(.34,group.position.y*.60):0;camera.position.y+=lift;camera.up.copy(upY);camera.lookAt(target.x,target.y+lift,target.z);
 const u=entrance&&state.entranceRare?elapsed/duration:0;
 const quint=x=>{x=clamp(x,0,1);return x*x*x*(10+x*(-15+6*x))};
 const k=u>0?quint((u-.065)/.185)*(1-quint((u-.52)/.14)):0;
 const gate=k>.9995;
 if(gate!==lastGate){lastGate=gate;outsideBell.forEach(o=>o.visible=!gate);stageParts.forEach(o=>o.visible=!gate)}
 let z=1;
 if(k>0){
   group.updateMatrixWorld(true);lamp.shade.getWorldQuaternion(peekWorldQ);
   // One quick curious look, a brief hesitation, then a slower returning glance.
   const glance=-.18+.42*quint((u-.27)/.075)-.33*quint((u-.38)/.115)+.09*quint((u-.49)/.045);
   const breathe=.018*Math.sin(Math.PI*clamp((u-.25)/.27,0,1));
   peekAim.set(.047*Math.sin(glance*2),-.15,.014);lamp.shade.localToWorld(peekAim);
   peekEye.set(.30*Math.sin(glance*3),-1.72-breathe,.32);lamp.shade.localToWorld(peekEye);
   peekUp.set(0,0,-1).applyQuaternion(peekWorldQ);
   trackAim.copy(target).lerp(peekAim,k);
   baseDir.copy(camera.position).sub(target).normalize();
   peekDir.copy(peekEye).sub(peekAim).normalize();
   baseDir.lerp(peekDir,k).normalize();
   const nearDist=peekEye.distanceTo(peekAim);
   const radius=Math.exp((1-k)*Math.log(r)+k*Math.log(nearDist));
   camera.position.copy(trackAim).addScaledVector(baseDir,radius);
   viewUp.copy(upY).lerp(peekUp,k).normalize();
   // Avoid near-parallel look-up at the mid-orbit; retain a continuous screen roll.
   if(Math.abs(viewUp.dot(baseDir))>.98)viewUp.addScaledVector(baseDir,-viewUp.dot(baseDir)).normalize();
   camera.up.copy(viewUp);camera.lookAt(trackAim);
   const needed=nearDist*Math.tan(camera.fov*Math.PI/360)*Math.hypot(camera.aspect,1)/.435;
   z=Math.exp(k*Math.log(Math.max(1,needed)));
 }
 if(Math.abs(camera.zoom-z)>1e-6){camera.zoom=z;camera.updateProjectionMatrix()}
 canvas.dataset.headCloseup=gate?'1':'0';
}
 function draw(time=performance.now(),immediate=false){if(disposed||contextLost||state.paused||document.hidden)return;let dt=last?clamp((time-last)/1000,.005,.075):.016;last=time;let a=immediate?1:1-Math.exp(-dt*9);brightness+=(want-brightness)*a;warmth+=(warmWant-warmth)*a;yaw+=(goalYaw-yaw)*a;pitch+=(goalPitch-pitch)*a;if(!entrance)updateMode(immediate?0:dt);cameraPose();
  // Determine true articulated pose first; idle and gesture poses never compete.
  if(entrance){if(!immediate&&!state.paused)elapsed=Math.min(duration,elapsed+dt);entrancePose(elapsed);if(elapsed>=duration){entrance=false;armIdle()}}
  else if(idleState!=='awake'){if(!motionAllowed())resetSleep();else idleFrame(immediate?0:dt)}
  else if(reaction){if(!motionAllowed())clearReaction();else reactionFrame(immediate?0:dt);}
  else applyReaction(neutral.slice());
  updateEmotion(immediate?0:dt);
  // Preserve underlying appearance; emotion and sleep are a reversible visual overlay only.
  const idleTint=state.emotionEnabled?sleepBlend*.68:0;
  const transient=idleState==='awake'?emoMix:0;
  const tint=idleTint>0?hue.sleep:emoHue,overlay=Math.max(idleTint,transient);
  const shown=Math.max(brightness*(1-.79*sleepBlend),transient*.38),warmthT=clamp((warmth-.5)/.5,0,1),enhancedMix=state.warmth!=null?(state.continuous?warmthT*warmthT*(3-2*warmthT):state.enhanced?1:0)*warmth*warmth*.18:0;
  lamp.core.color.setHex(0xe6dbc8).lerp(cMix.copy(cWarm0).lerp(cWarm1,warmth).lerp(cEnhanced,enhancedMix),shown).lerp(tint,overlay*.84);
  lamp.core.emissive.copy(cEmit0).lerp(cEmit1,warmth).lerp(cEnhanced,enhancedMix).lerp(tint,overlay*.91);
  lamp.core.emissiveIntensity=.012+Math.pow(shown,1.12)*(1.33-.26*warmth);
  lamp.glass.color.setHex(0xfff0d9).lerp(cMix.copy(cGlass0).lerp(cGlass1,warmth).lerp(cEnhanced,enhancedMix),shown).lerp(tint,overlay*.68);
  lamp.glass.emissive.copy(cEmit0).lerp(cEmit1,warmth).lerp(cEnhanced,enhancedMix).lerp(tint,overlay*.88);lamp.glass.emissiveIntensity=.008+Math.pow(shown,1.15)*(.24+.08*warmth);
  lamp.light.color.copy(cLight0).lerp(cLight1,warmth).lerp(cEnhanced,enhancedMix).lerp(tint,overlay*.88);lamp.light.intensity=.035+Math.pow(shown,1.22)*17.0;
  pool.material.color.copy(cGlow0).lerp(cGlow1,warmth).lerp(cEnhanced,enhancedMix).lerp(tint,overlay*.86);halo.material.color.copy(cGlow0).lerp(cGlow1,warmth).lerp(cEnhanced,enhancedMix).lerp(tint,overlay*.88);
  const air=pose[3]||0;pool.material.opacity=Math.pow(shown,1.15)*.96*(1-.30*clamp(air/.24,0,1));halo.material.opacity=Math.pow(shown,1.35)*.53;
  // Same visual input and reversible emotional tint as the bulb. No timers, postprocessing
  // or additional draws outside the existing renderer. Bright enough to read on white.
  const beamAlpha=Math.pow(shown,.83)*.60*(state.ambient?.34:1);
  beamTint.copy(beamColor0).lerp(beamColor1,warmth).lerp(tint,overlay*.91);
  beamMaterial.uniforms.strength.value=beamAlpha;
  beam.visible=!lastGate&&beamAlpha>.004;
  canvas.dataset.beamOpacity=beamAlpha.toFixed(4);canvas.dataset.beamAperture=[lamp.aperture.radius,beamRadius,lamp.aperture.y].map(v=>v.toFixed(4)).join(',');
  // Reuse vectors; update from the actual articulated head after pose. The light pool
  // follows the intersection with the stage rather than staying painted on the floor.
  lamp.shade.updateWorldMatrix(true,false);
  beamOrigin.set(0,lamp.aperture.y,0).applyMatrix4(lamp.shade.matrixWorld);
  beamDirection.set(0,-1,0).transformDirection(lamp.shade.matrixWorld);
  const toFloor=beamDirection.y<-.01?(.009-beamOrigin.y)/beamDirection.y:Infinity;
  const floorReach=toFloor>=0&&Number.isFinite(toFloor)?1-smooth((toFloor-2.2)/1.15):0;
  if(floorReach>0){
    pool.position.set(beamOrigin.x+beamDirection.x*toFloor,.009,beamOrigin.z+beamDirection.z*toFloor);
    const angleSpread=clamp(1+(.99+beamDirection.y)*.65,1,1.55);
    pool.scale.set(angleSpread,1.10,1);
    pool.rotation.z=Math.atan2(beamDirection.x,beamDirection.z);
  }
  pool.material.opacity*=floorReach;
  halo.position.set(0,-.265,.035).applyMatrix4(lamp.shade.matrixWorld);
  canvas.dataset.beamOrigin=beamOrigin.toArray().map(v=>v.toFixed(4)).join(',');
  canvas.dataset.beamDirection=beamDirection.toArray().map(v=>v.toFixed(4)).join(',');
  canvas.dataset.beamPool=[pool.position.x,pool.position.z,floorReach].map(v=>v.toFixed(4)).join(',');
 
 
  canvas.dataset.entrancePhase=entrance?"playing":pendingEntrance?"pending":state.entrancePlayed?"done":"off";canvas.dataset.entranceElapsed=elapsed.toFixed(3);canvas.dataset.appearanceMode=state.mode;canvas.dataset.appearanceMix=String(modeMix.toFixed(4));canvas.dataset.appearanceBrightness=String(brightness.toFixed(4));canvas.dataset.appearanceWarmth=String(warmth.toFixed(4));canvas.dataset.visualBrightness=String(shown.toFixed(4));
  canvas.dataset.pose=pose.map(v=>v.toFixed(5)).join(',');canvas.dataset.sleepBlend=String(sleepBlend.toFixed(4));canvas.dataset.emotion=idleState==='asleep'?'sleep':idleState==='dozing'?'drowsy':idleState==='waking'?'waking':emotionName;canvas.dataset.emotionMix=String(overlay.toFixed(4));cameraPose();
  renderer.render(scene,camera);
 }
 let lastAmbientFrame=0;function tick(t){raf=0;if(disposed||contextLost||state.paused||document.hidden)return;if(!measureViewport()){waitViewport();return}if(pendingEntrance&&!state.ambient){const box=el.getBoundingClientRect();if(!el.isConnected||box.width<2||box.height<2)return;pendingEntrance=false;if(!state.entrancePlayed&&!modeInstant()){state.entrancePlayed=true;entrance=true;elapsed=0;modeMix=modeFrom=0;modeTime=0;entrancePose(0);draw(t,true);schedule();return}}if(state.ambient&&t-lastAmbientFrame<65){raf=requestAnimationFrame(tick);return}lastAmbientFrame=t;draw(t);if(Math.abs(brightness-want)+Math.abs(warmth-warmWant)+Math.abs(yaw-goalYaw)+Math.abs(pitch-goalPitch)>.001||entrance||reactionMoving()||modeMoving()||emotionMoving()||idleMoving())raf=requestAnimationFrame(tick)}
 function schedule(){if(!state.paused&&!disposed&&!contextLost&&!document.hidden&&!raf)raf=requestAnimationFrame(tick)}
 function stopViewportRetry(){if(viewportTimer){clearTimeout(viewportTimer);viewportTimer=0}viewportRetry=0}
 function measureViewport(){if(disposed||contextLost||state.paused||document.hidden||!el.isConnected)return false;
   const r=el.getBoundingClientRect(),w=Math.round(r.width),h=Math.round(r.height);if(w<=2||h<=2)return false;
   if(w!==width||h!==height){width=w;height=h;renderer.setSize(width,height,false);canvas.style.width='100%';canvas.style.height=height+'px';camera.aspect=width/height;camera.fov=camera.aspect<.84?35:31;camera.updateProjectionMatrix()}
   stopViewportRetry();return true;
 }
 // Android freeform may deliver its first DOM size after page-ready with no reliable
 // initial ResizeObserver callback. A bounded retry waits for a drawable surface;
 // native layout/scroll and ordinary resize events can re-arm after the budget.
 function waitViewport(){if(disposed||contextLost||state.paused||document.hidden||viewportTimer||viewportRetry>=8)return;
   const delays=[16,32,64,100,150,220,320,420];viewportTimer=setTimeout(()=>{viewportTimer=0;if(measureViewport()){last=0;draw(performance.now(),true);schedule()}else waitViewport()},delays[viewportRetry++]);
 }
 function resize(){if(disposed||state.paused||document.hidden)return;if(contextLost&&!recoverContext())return;
   if(!measureViewport()){waitViewport();return}draw(performance.now(),true);if(pendingEntrance)schedule()
 }
 // Skin changes update only authored surfaces, not the bulb or the emotion/motion state.
 let appliedFinish=null,glaze=null,paint=null;
 const surf=lamp.surfaces;const originalSurface=[surf.ivory,surf.ceramic,surf.satin,surf.silver,surf.rubber,surf.inner].map(m=>({color:m.color.getHex(),roughness:m.roughness,metalness:m.metalness,clearcoat:m.clearcoat,clearcoatRoughness:m.clearcoatRoughness}));
 function discardFinish(){if(glaze){glaze.dispose();glaze=null}if(paint){paint.dispose();paint=null}surf.head.material=surf.ivory}
 function applyFinish(id){
   if(!validSkin(id)||id===appliedFinish)return;
   const was=appliedFinish;appliedFinish=id;discardFinish();
   if(id==='original'){
     if(was!==null){[surf.ivory,surf.ceramic,surf.satin,surf.silver,surf.rubber,surf.inner].forEach((m,i)=>{const v=originalSurface[i];m.color.setHex(v.color);m.roughness=v.roughness;m.metalness=v.metalness;if(v.clearcoat!==undefined){m.clearcoat=v.clearcoat;m.clearcoatRoughness=v.clearcoatRoughness}});fill.color.setHex(0xf0f3f7);beamColor0.setHex(0xb7c7d1);beamColor1.setHex(0xf7ab39)}
   }else{
     const f=finishes[id],s=f.sw;
     const film=(m,c,r)=>{m.color.setHex(c);m.roughness=r;m.metalness=f.metal;m.clearcoat=f.coat;m.clearcoatRoughness=f.coatR;};
     film(surf.ivory,s[1],f.rough);film(surf.ceramic,s[2],f.baseR);
     surf.satin.color.setHex(s[3]);surf.satin.roughness=f.trimR;surf.satin.metalness=f.trimM;
     surf.silver.color.setHex(s[4]);surf.silver.roughness=f.trimR;surf.silver.metalness=f.trimM;
     surf.rubber.color.setHex(s[5]);surf.inner.color.setHex(s[6]);fill.color.setHex(s[10]);beamColor0.setHex(s[8]);beamColor1.setHex(s[9]);
     glaze=finishGlaze(id,s);paint=surf.ivory.clone();paint.color.setHex(glaze?0xffffff:s[0]);paint.map=glaze;/* Existing lathe profile begins at the crown and descends: its exterior winds backwards. Cull the inward-wound face on themed glaze only. */paint.side=T.BackSide;paint.needsUpdate=true;surf.head.material=paint;
   }
   canvas.dataset.lampSkin=id;schedule();
 }

 function updateAppearance(){if(contextLost)return;
   const nextBrightness=appearanceBrightness(),nextWarmth=appearanceWarmth();const changed=nextBrightness!==want||nextWarmth!==warmWant||state.enhanced!==enhancedWant||state.continuous!==continuousWant;want=nextBrightness;warmWant=nextWarmth;enhancedWant=state.enhanced;continuousWant=state.continuous;
   const goal=state.mode==='manual'?1:0;
   const modeChange=goal!==modeGoal;if(modeChange){modeFrom=modeMix;modeGoal=goal;modeTime=0;if(modeInstant()&&!entrance){modeMix=goal;modeTime=.58}}
   const manual=state.mode==='manual',known=manual?state.brightness!=null:state.lux!=null;
   stat.textContent=known?'':manual?'暂无显示器亮度':'未连接 · 暂无感光数据';stat.hidden=known;
   canvas.setAttribute('aria-label',(manual?(known?'三维台灯，手动 '+Math.round(state.brightness)+'%':'三维台灯，手动亮度暂无数据'):(known?'三维台灯，自动 '+Math.round(state.lux)+' lx':'三维台灯，暂无感光数据'))+'；轻点点头，双击小跳，长按探头，拖动或方向键旋转，Enter 点头');
   if(changed||modeChange)schedule();
 }
 function setLux(v){updateAppearance()}
 function pause(v){
   if(v){stopViewportRetry();last=0;cancelPointer();emptyEmotion();resetSleep();if(raf){cancelAnimationFrame(raf);raf=0}}else{stopViewportRetry();last=0;resize();armIdle();schedule()}
 }
 const ray=new T.Raycaster(),pointer=new T.Vector2();
 function hitLamp(e){
   const r=canvas.getBoundingClientRect();if(!r.width||!r.height)return false;
   pointer.set((e.clientX-r.left)/r.width*2-1,1-(e.clientY-r.top)/r.height*2);ray.setFromCamera(pointer,camera);
   return ray.intersectObject(lamp.root,true).some(x=>x.object.isMesh);
 }
 const TAP_WINDOW=260,DRAG_STEP=8,HOLD_DELAY=430;
 function down(e){
   if(state.paused||disposed||e.button>0||e.isPrimary===false||drag)return;
   const waking=e.isTrusted?noteActivity():false;const hit=hitLamp(e),now=performance.now();
   const double=!!pendingTap&&hit&&now-pendingTap.at<=TAP_WINDOW&&Math.hypot(e.clientX-pendingTap.x,e.clientY-pendingTap.y)<=32;
   if(double)clearTap();
   drag={id:e.pointerId,startX:e.clientX,startY:e.clientY,x:e.clientX,y:e.clientY,at:now,moved:false,long:false,hit,double,blocked:entrance||waking};
   try{canvas.setPointerCapture(e.pointerId)}catch(_){}
   if(hit&&!entrance&&motionAllowed()){longTimer=setTimeout(()=>{
     longTimer=0;if(drag&&drag.id===e.pointerId&&!drag.moved&&!drag.blocked&&motionAllowed()&&!entrance){
       clearTap();drag.long=setReaction('hold');
     }
   },HOLD_DELAY)}
 }
 function move(e){
   if(!drag||drag.id!==e.pointerId)return;
   if(!drag.moved){
     if(Math.hypot(e.clientX-drag.startX,e.clientY-drag.startY)<=DRAG_STEP)return;
     drag.moved=true;clearLong();clearTap();clearReaction();emptyEmotion();if(idleState!=='awake'){resetSleep();armIdle()}cancelEntrance();canvas.style.cursor='grabbing';
   }
   goalYaw+=(e.clientX-drag.x)*.010;goalPitch=clamp(goalPitch+(e.clientY-drag.y)*.006,-.04,.66);drag.x=e.clientX;drag.y=e.clientY;schedule();
 }
 function up(e){
   if(!drag||drag.id!==e.pointerId)return;const d=drag;drag=null;clearLong();canvas.style.cursor='grab';
   try{if(canvas.hasPointerCapture(e.pointerId))canvas.releasePointerCapture(e.pointerId)}catch(_){}
   if(d.moved){if(e.isTrusted){noteActivity();if(!d.blocked&&state.emotionEnabled)setReaction('curious')}schedule();return}if(d.blocked){schedule();return}
   if(d.long){releaseHold();schedule();return}
   if(!d.hit||!motionAllowed()||entrance||performance.now()-d.at>HOLD_DELAY+80)return;
   if(d.double){clearTap();setReaction('double');return}
   clearTap();pendingTap={x:e.clientX,y:e.clientY,at:performance.now()};
   tapTimer=setTimeout(()=>{tapTimer=0;pendingTap=null;if(!drag&&motionAllowed()&&!entrance)setReaction('tap')},TAP_WINDOW);
 }
 function cancelled(e){if(drag&&drag.id===e.pointerId){cancelPointer();schedule()}}
 // Ignore the native context menu: long-press is this character's gesture, not HTML selection.
 function noMenu(e){e.preventDefault()}
 // Native Android sends a redundant terminal event only after WebView receives ACTION_UP.
 // Idempotent: a captured DOM pointerup already cleared drag. Never converts a drag/cancel into a tap.
 function finishTouch(cancelledNative=false){
   if(!drag)return false;
   if(cancelledNative){cancelPointer();schedule();return true}
   if(!drag.long||drag.moved||drag.blocked)return false;
   const id=drag.id;up({pointerId:id,isTrusted:false,clientX:drag.x,clientY:drag.y});return true
 }
 function lost(e){if(drag&&drag.id===e.pointerId){if(drag.long&&!drag.moved){finishTouch(false)}else cancelled(e)}}

 function keydown(e){
   const delta=.20;if(e.isTrusted)noteActivity();
   if(e.key==='Enter'||e.key===' '){e.preventDefault();if(!e.repeat&&!drag&&!entrance){clearTap();setReaction('tap')}return}
   if(e.key==='ArrowLeft')goalYaw-=delta;else if(e.key==='ArrowRight')goalYaw+=delta;else if(e.key==='ArrowUp')goalPitch=clamp(goalPitch+delta*.5,-.04,.66);else if(e.key==='ArrowDown')goalPitch=clamp(goalPitch-delta*.5,-.04,.66);else if(e.key==='Home'){goalYaw=-2.34;goalPitch=-.035}else return;
   cancelPointer();emptyEmotion();if(idleState!=='awake'){resetSleep();armIdle()}cancelEntrance();e.preventDefault();schedule()
 }
 function visibility(){if(document.hidden){stopViewportRetry();last=0;cancelPointer();emptyEmotion();resetSleep();if(raf){cancelAnimationFrame(raf);raf=0}}else{stopViewportRetry();last=0;resize();armIdle();schedule()}}
 document.addEventListener('visibilitychange',visibility);
 canvas.addEventListener('pointerdown',down);canvas.addEventListener('pointermove',move);canvas.addEventListener('pointerup',up);canvas.addEventListener('pointercancel',cancelled);canvas.addEventListener('lostpointercapture',lost);canvas.addEventListener('contextmenu',noMenu);document.addEventListener('pointerup',up,true);document.addEventListener('pointercancel',cancelled,true);canvas.addEventListener('keydown',keydown);
 canvas.addEventListener('webglcontextlost',e=>{if(disposed)return;e.preventDefault();contextLost=true;restorePending=false;pause(true);stat.hidden=false;stat.textContent='3D 渲染已暂停'});
 function recoverContext(){if(!contextLost)return true;if(!restorePending||restoreCount>=1||state.paused||document.hidden)return false;restorePending=false;restoreCount++;
  try{envTarget.dispose();envTarget=studioEnvironment(renderer);scene.environment=envTarget.texture;contextLost=false;last=0;updateAppearance();return true}
  catch(_){contextLost=true;stat.hidden=false;stat.textContent='3D 渲染不可用';return false}}
 canvas.addEventListener('webglcontextrestored',()=>{if(disposed||!contextLost||restoreCount>=1)return;restorePending=true;resize();armIdle();schedule()});
 
 const ro=typeof ResizeObserver==='function'?new ResizeObserver(resize):null;if(ro)ro.observe(el);window.addEventListener('resize',resize);
 function dispose(){discardFinish();cancelPointer();emptyEmotion();resetSleep();document.removeEventListener('visibilitychange',visibility);document.removeEventListener('pointerup',up,true);document.removeEventListener('pointercancel',cancelled,true);disposed=true;stopViewportRetry();if(raf)cancelAnimationFrame(raf);if(ro)ro.disconnect();window.removeEventListener('resize',resize);scene.traverse(o=>{o.geometry?.dispose();if(o.material){if(o.material.map)o.material.map.dispose();o.material.dispose()}});envTarget.dispose();renderer.dispose();try{renderer.forceContextLoss()}catch(_){}el.replaceChildren();}
 function playEntrance(request={}){if(disposed||contextLost||state.entrancePlayed||pendingEntrance||modeInstant())return false;pendingEntrance=true;schedule();return true}
 applyFinish(state.skin);resize();setLux(state.lux);armIdle();schedule();return {applyFinish,dispose,resize,setLux,pause,playEntrance,react,updateAppearance,noteActivity,setEmotionEnabled,setIdleEnabled,finishTouch,noteHostActivity};
}
window.DuoLamp=Object.freeze({setSkin,mount(element,options={}){const el=typeof element==='string'?document.getElementById(element):element;if(!el)return false;if(state.inst)state.inst.dispose();state.inst=createInstance(el,options);return !!state.inst},setLux(value){state.lux=typeof value==='number'&&Number.isFinite(value)?clamp(value,0,1000000):null;state.inst?.updateAppearance()},setAppearance(part){return setAppearance(part)},setPaused(v){state.paused=!!v;state.inst?.pause(state.paused)},setAmbientMode(v){state.ambient=!!v;state.inst?.resize()},resize(){state.inst?.resize()},playEntrance(options={}){return state.inst?.playEntrance(options)??false},react(kind){return state.inst?.react(kind)??false},noteActivity(){return state.inst?.noteActivity()??false},finishTouch(cancelled=false){return state.inst?.finishTouch(!!cancelled)??false},noteHostActivity(ageMs=0){return state.inst?.noteHostActivity(ageMs)??false},setEmotionEnabled(enabled){const on=!!enabled;if(on===state.emotionEnabled)return;state.emotionEnabled=on;state.inst?.setEmotionEnabled(on)},setIdleEnabled(enabled){const on=!!enabled;if(on===state.idleEnabled)return;state.idleEnabled=on;state.inst?.setIdleEnabled(on)},dispose(){state.inst?.dispose();state.inst=null}});

