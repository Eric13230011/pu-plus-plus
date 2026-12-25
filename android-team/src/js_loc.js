(function(){try{ if(!window.PuLoc)return; if(window.__puLocUi)return; window.__puLocUi=true; var API='https://apis.pocketuni.net'; var app=document.getElementById('appCard'); var bar=document.querySelector('.view-tabs'); var listView=document.getElementById('viewList'); var mineView=document.getElementById('viewMine'); if(!app||!bar||!listView||!mineView)return; function session(){try{return JSON.parse(localStorage.getItem('pu_finder_session')||'null');}catch(e){return null;}} function st(){try{return JSON.parse(PuLoc.info());}catch(e){return null;}} function toast(m){try{PuLoc.toast(String(m));}catch(e){}} function el(t,c,x){var e=document.createElement(t);if(c)e.className=c;if(x!=null)e.textContent=x;return e;} function num(v){var n=parseFloat(v);return isNaN(n)?null:n;} /* ================= 第三个主功能：定位签到 ================= */ var tab=el('button','view-tab','定位签到'); tab.type='button';tab.id='puLocTab';tab.setAttribute('role','tab');tab.setAttribute('aria-selected','false'); bar.appendChild(tab); var view=el('div');view.id='viewLoc';view.hidden=true; var head=el('div','toolbar'); var whoLine=el('div','who-line'); var who=el('div','who'); who.appendChild(el('span',null,'定位签到')); who.appendChild(el('small',null,'地图选点 · 远程签到')); whoLine.appendChild(who); head.appendChild(whoLine);
view.appendChild(head); /* ---------- 地图选点 ---------- */ var mapWrap=el('div'); mapWrap.id='puLocMap'; mapWrap.style.cssText='position:relative;height:240px;border-radius:12px;overflow:hidden;background:#e9e5de;border:1px solid #e8e3da;touch-action:none;'; var mapTiles=el('div'); mapTiles.style.cssText='position:absolute;inset:0;'; mapWrap.appendChild(mapTiles); var cross=el('div'); cross.style.cssText='position:absolute;left:50%;top:50%;width:18px;height:18px;margin:-9px 0 0 -9px;pointer-events:none;'; cross.innerHTML='<div style="position:absolute;left:8px;top:0;width:2px;height:18px;background:#f26b1d"></div><div style="position:absolute;top:8px;left:0;height:2px;width:18px;background:#f26b1d"></div>'; mapWrap.appendChild(cross); var zoomBox=el('div'); zoomBox.style.cssText='position:absolute;right:8px;top:8px;display:flex;flex-direction:column;gap:6px;'; var zin=el('button',null,'＋');zin.type='button'; var zout=el('button',null,'－');zout.type='button'; [zin,zout].forEach(function(b){b.style.cssText='width:32px;height:32px;border-radius:8px;border:1px solid #e8e3da;background:#fff;color:#22201d;font-size:16px;font-weight:700;line-height:1;cursor:pointer;box-shadow:0 4px 10px -6px rgba(0,0,0,.4)';}); zoomBox.appendChild(zin);zoomBox.appendChild(zout); mapWrap.appendChild(zoomBox); var baseBtn=el('button',null,'矢量图'); baseBtn.type='button'; baseBtn.style.cssText='position:absolute;left:8px;top:8px;padding:6px 10px;border-radius:8px;border:1px solid #e8e3da;background:rgba(255,255,255,.92);color:#22201d;font-size:12px;font-weight:700;line-height:1;cursor:pointer;box-shadow:0 4px 10px -6px rgba(0,0,0,.4)'; mapWrap.appendChild(baseBtn); view.appendChild(mapWrap); var coordLine=el('div'); coordLine.style.cssText='display:flex;align-items:center;justify-content:space-between;gap:8px;margin:8px 2px 12px;font-size:13px;color:#7a756d'; var coordTxt=el('span',null,''); var coordHint=el('span',null,'拖图对准地点'); coordLine.appendChild(coordTxt);coordLine.appendChild(coordHint); view.appendChild(coordLine);
/* ---------- 从「我的报名」进来的签到条 ---------- */
var signTarget=null;
var signBar=el('div');
signBar.id='puSignBar';
signBar.style.cssText='display:none;align-items:center;gap:10px;margin:8px 2px 0;padding:10px 12px;border-radius:12px;background:#fff4ea;border:1px solid #f6cdb2';
var signTxt=el('div',null,'');
signTxt.style.cssText='flex:1;min-width:0;font-size:12.5px;line-height:1.45;color:#22201d';
var signGo=el('button',null,'确认签到');
signGo.type='button';
signGo.style.cssText='flex:none;border:0;border-radius:10px;background:#f26b1d;color:#fff;font-weight:700;font-size:13px;padding:9px 12px';
var signCancel=el('button','tool-btn','取消');
signCancel.type='button';
signCancel.style.cssText='flex:none;font-size:12px;padding:7px 10px';
signBar.appendChild(signTxt);signBar.appendChild(signGo);signBar.appendChild(signCancel);
view.insertBefore(signBar,mapWrap);
function syncSignBar(){
if(!signBar)return;
if(signTarget){
signTxt.textContent='正在给「'+signTarget.name+'」选点：把准星放到活动地点，然后点「确认签到」。';
signBar.style.display='flex';
}else{
signBar.style.display='none';
}
}
function refreshMine(){
try{var b=document.getElementById('mineRefresh');if(b)b.click();}catch(e){}
}
function startSign(aid,name,place){
if(!aid){toast('没取到活动 id');return;}
signTarget={id:aid,name:name||'该活动',addr:String(place||'').replace(/（.*$/,'').trim()};
if(view.hidden){openLoc();}else{syncSignBar();paintPresets();}
try{window.scrollTo({top:0,behavior:'smooth'});}catch(e){}
}
function confirmSign(){
if(!signTarget){toast('没有要签到的活动');return;}
var t=signTarget;
signGo.disabled=true;signGo.textContent='提交中';
doSign(t.id,null,function(ok){
signGo.disabled=false;signGo.textContent='确认签到';
if(ok){
try{if(PuLoc.markAutoSignDone)PuLoc.markAutoSignDone(t.id);}catch(e){}
try{asPaint();}catch(e){}
signTarget=null;syncSignBar();refreshMine();
var mineTab=document.querySelector('[data-view="mine"]');
if(mineTab)mineTab.click();
}
});
}
signGo.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();confirmSign();},true);
signCancel.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();signTarget=null;syncSignBar();paintPresets();},true);
 var form=el('div'); form.style.padding='0 2px'; function fieldRow(label,id,ph,hint){ var w=el('div','field'); w.appendChild(el('span',null,label)); var row=el('div','row'); var inp=document.createElement('input'); inp.type='text';inp.id=id;inp.placeholder=ph||'';inp.autocomplete='off'; row.appendChild(inp); w.appendChild(row); if(hint)w.appendChild(el('small','fhint',hint)); form.appendChild(w); return inp; } var latIn=fieldRow('纬度','puLocLat','32.205100','可以直接改数字，地图会跟着走'); var lngIn=fieldRow('经度','puLocLng','118.717200',''); var nameIn=fieldRow('备注','puLocName','图书馆 / 三教','只存本机'); var btnRow=el('div'); btnRow.style.cssText='display:flex;gap:8px;flex-wrap:wrap;margin:2px 0 16px'; function mkBtn(txt,primary,fn){ var b=el('button',primary?'':'tool-btn',txt); b.type='button'; if(primary){b.style.cssText='background:#f26b1d;border-color:#f26b1d;color:#fff;font-weight:700;';} b.addEventListener('click',fn); btnRow.appendChild(b); return b; } mkBtn('存为预设',true,function(){ var la=num(latIn.value),ln=num(lngIn.value); if(la===null||ln===null){toast('经纬度格式不对');return;} try{if(PuLoc.addPresetOf){PuLoc.addPresetOf(presetScope(),nameIn.value||'未命名',la,ln);}else{PuLoc.addPreset(nameIn.value||'未命名',la,ln);}}catch(e){}
PuLoc.saveTarget(la,ln,nameIn.value||''); toast(signTarget?('已存为「'+signTarget.name+'」的预设'):'已存为预设'); setTimeout(paintPresets,200); }); mkBtn('重定地图',false,function(){ var la=num(latIn.value),ln=num(lngIn.value); if(la===null||ln===null||la<-90||la>90||ln<-180||ln>180){toast('经纬度格式不对');return;} setCenter(la,ln); }); form.appendChild(btnRow);  /* ---------- 常用坐标 ---------- */ var presetTitle=el('span',null,'本活动预设（点一下即套用）');presetTitle.id='puPresetTitle'; presetTitle.style.cssText='font-size:12.5px;color:#7a756d;font-weight:700'; form.appendChild(presetTitle); var presetBox=el('div'); presetBox.id='puLocPresets'; presetBox.style.cssText='display:flex;flex-wrap:wrap;gap:8px;margin:8px 0 16px'; form.appendChild(presetBox);  var tip=el('div','hint'); tip.innerHTML='<b>怎么用</b><br>对准地点后「存为预设」，下次一点即用；我的报名卡片点「定位签到」回到本页。';form.appendChild(tip); view.appendChild(form); mineView.parentNode.insertBefore(view,mineView.nextSibling); /* ---------- 地图：Mapbox GL 矢量（默认）/ 高德高清栅格（自动降级） ---------- */ var MAPBOX_TOKEN=''; /* 可选：填你自己的 Mapbox 公开 token（pk....）；留空时使用高德栅格底图 */ var mz=17,mwx=0,mwy=0,mapReady=false,mapMode='none',glMap=null,glHost=null,mapBooted=false; var pending={lat:32.2051,lng:118.7172}; var syncRaf=0; function clampZ(z){return Math.max(4,Math.min(19,z));} function project(lat,lng,z){ var n=Math.pow(2,z); var x=(lng+180)/360*n; var s=Math.sin(lat*Math.PI/180); var y=(0.5-Math.log((1+s)/(1-s))/(4*Math.PI))*n; return {x:x*256,y:y*256}; } function unproject(wx,wy,z){ var n=Math.pow(2,z); var lng=wx/(256*n)*360-180; var yn=wy/(256*n); var lat=Math.atan(Math.sinh(Math.PI*(1-2*yn)))*180/Math.PI; return {lat:lat,lng:lng}; } function normLL(lat,lng){ return {lat:Math.max(-90,Math.min(90,lat)),lng:((lng+540)%360)-180}; } function paintCoord(lat,lng){ var c=normLL(lat,lng); coordTxt.textContent=c.lat.toFixed(6)+', '+c.lng.toFixed(6); if(document.activeElement!==latIn)latIn.value=c.lat.toFixed(6); if(document.activeElement!==lngIn)lngIn.value=c.lng.toFixed(6); } /* ===== 栅格降级实现（高德 512px 高清瓦片 + CSS 位移拖动） ===== */ var rasterRetry=0; function renderRaster(){ if(!mapTiles)return; var r=mapWrap.getBoundingClientRect(); var w=Math.round(r.width)||mapWrap.clientWidth; var h=Math.round(r.height)||mapWrap.clientHeight; if(!w||!h){ if(!rasterRetry){rasterRetry=1;requestAnimationFrame(function(){rasterRetry=0;if(view&&!view.hidden)renderRaster();});} return; } var n=Math.pow(2,mz); var left=mwx-w/2,top=mwy-h/2; var x0=Math.floor(left/256),x1=Math.floor((left+w)/256); var y0=Math.floor(top/256),y1=Math.floor((top+h)/256); var html=''; for(var tx=x0;tx<=x1;tx++){ for(var ty=y0;ty<=y1;ty++){ if(ty<0||ty>=n)continue; var sx=((tx%n)+n)%n; var host='wprd0'+(1+((tx+ty+4)%4)); var src='https://'+host+'.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=2&style=8&x='+sx+'&y='+ty+'&z='+mz; html+='<img src="'+src+'" draggable="false" style="position:absolute;width:256px;height:256px;left:'+(tx*256-left)+'px;top:'+(ty*256-top)+'px;pointer-events:none;user-select:none">'; }} mapTiles.innerHTML=html; var c=normLL(unproject(mwx,mwy,mz).lat,unproject(mwx,mwy,mz).lng); paintCoord(c.lat,c.lng); } function rasterSetCenter(lat,lng){ var p=project(lat,lng,mz); mwx=p.x;mwy=p.y;mapReady=true; renderRaster(); } var rDrag=false,rLX=0,rLY=0,rDX=0,rDY=0,rBound=false; function rasterInit(){ if(rBound)return; rBound=true; mapWrap.addEventListener('pointerdown',function(e){ if(mapMode!=='raster')return; rDrag=true;rLX=e.clientX;rLY=e.clientY; try{mapWrap.setPointerCapture(e.pointerId);}catch(err){} }); mapWrap.addEventListener('pointermove',function(e){ if(!rDrag||mapMode!=='raster')return; var mx=e.clientX-rLX,my=e.clientY-rLY; rLX=e.clientX;rLY=e.clientY; rDX+=mx;rDY+=my; mapTiles.style.transform='translate3d('+rDX+'px,'+rDY+'px,0)'; var c=normLL(unproject(mwx-rDX,mwy-rDY,mz).lat,unproject(mwx-rDX,mwy-rDY,mz).lng); coordTxt.textContent=c.lat.toFixed(6)+', '+c.lng.toFixed(6); if(Math.abs(rDX)>180||Math.abs(rDY)>180){ mwx-=rDX;mwy-=rDY;rDX=0;rDY=0; mapTiles.style.transform=''; renderRaster(); } }); var commit=function(){ if(!rDrag)return; rDrag=false; if(rDX||rDY){ mwx-=rDX;mwy-=rDY;rDX=0;rDY=0; mapTiles.style.transform=''; renderRaster(); } }; mapWrap.addEventListener('pointerup',commit); mapWrap.addEventListener('pointercancel',commit); mapWrap.addEventListener('pointerleave',commit); } /* ===== Mapbox GL 实现（矢量、惯性、高清） ===== */ function syncFromGL(){ if(syncRaf)return; syncRaf=requestAnimationFrame(function(){ syncRaf=0; if(!glMap)return; var c=glMap.getCenter(); paintCoord(c.lat,c.lng); }); } function fallbackRaster(reason){ if(mapMode==='raster')return; try{if(glMap)glMap.remove();}catch(e){} glMap=null; if(glHost&&glHost.parentNode)glHost.parentNode.removeChild(glHost); glHost=null; mapTiles.style.display=''; mapMode='raster'; rasterInit(); rasterSetCenter(pending.lat,pending.lng); baseBtn.textContent='路网图'; if(coordHint)coordHint.textContent='拖图对准地点'; } function buildGL(){ if(!MAPBOX_TOKEN||!window.mapboxgl)return false; try{if(mapboxgl.supported&&!mapboxgl.supported())return false;}catch(e){} try{mapboxgl.accessToken=MAPBOX_TOKEN;}catch(e){} glHost=document.createElement('div'); glHost.style.cssText='position:absolute;inset:0;display:none;'; mapWrap.insertBefore(glHost,mapTiles); try{ glMap=new mapboxgl.Map({ container:glHost, style:'mapbox://styles/mapbox/streets-v12', center:[pending.lng,pending.lat], zoom:(mz||16), attributionControl:false, logoPosition:'bottom-left', dragRotate:false, pitchWithRotate:false, touchPitch:false, fadeDuration:80, antialias:true, preserveDrawingBuffer:true }); }catch(e){ if(glHost&&glHost.parentNode)glHost.parentNode.removeChild(glHost); glHost=null; return false; } var glState={style:false,tiles:false,failed:false};
function glUpgrade(){
if(mapMode==='gl')return;
if(!glState.style)return;
mapMode='gl';mapReady=true;
if(glHost)glHost.style.display='block';
mapTiles.style.display='none';
baseBtn.textContent='矢量图';
try{glMap.resize();}catch(e){}
var c=glMap.getCenter();paintCoord(c.lat,c.lng);
}
function glFail(reason){
if(mapMode==='gl'||glState.failed)return;
glState.failed=true;
try{localStorage.setItem('pu_vec_fail_at',String(Date.now()));}catch(e){}
mapMode='raster';
if(glHost)glHost.style.display='none';
mapTiles.style.display='';
baseBtn.textContent='路网图';
try{if(glMap)glMap.remove();}catch(e){}
glMap=null;
if(glHost&&glHost.parentNode)glHost.parentNode.removeChild(glHost);
glHost=null;
toast('矢量底图暂时用不了（'+reason+'），先用路网图；点左上角「矢量图」可以重试');
}
function onStyle(){
var ok=false;
try{ok=glMap.isStyleLoaded();}catch(e){}
if(!ok)return;
glState.style=true;
glUpgrade();
}
glMap.on('load',onStyle);
glMap.on('styledata',onStyle);
glMap.on('idle',function(){
glState.tiles=true;
glUpgrade();
});
/* 有些 WebView 的 idle 事件不可靠：轮询瓦片状态，最多等 26 秒 */
var glPoll=setInterval(function(){
if(mapMode==='gl'||glState.failed||!glMap){
clearInterval(glPoll);
return;
}
try{if(glMap.areTilesLoaded()){glState.tiles=true;glUpgrade();clearInterval(glPoll);}}catch(e){}
},900);
setTimeout(function(){clearInterval(glPoll);},27000);
glMap.on('move',syncFromGL);
glMap.on('zoom',syncFromGL);
glMap.on('error',function(e){
var msg='';
var st=0;
try{msg=String((e&&e.error&&(e.error.message||e.error.reason))||'');st=Number((e&&e.error&&e.error.status)||0);}catch(x){}
window.__puLocGLerr=window.__puLocGLerr||[];
window.__puLocGLerr.push(st?('HTTP '+st+' '+msg):msg);
if(window.__puLocGLerr.length>20)window.__puLocGLerr.shift();
if(!glState.style&&(st===401||st===403||st===404))glFail('样式 '+st);
});
setTimeout(function(){if(!glState.style)glFail('15 秒没加载出样式');},15000);
setTimeout(function(){if(glState.style&&!glState.tiles)glFail('瓦片加载超时');},26000);
return true; } function loadMapbox(cb){ if(window.mapboxgl){cb(true);return;} var css=document.createElement('link'); css.rel='stylesheet'; css.href='https://api.mapbox.com/mapbox-gl-js/v2.15.0/mapbox-gl.css'; document.head.appendChild(css); var s=document.createElement('script'); s.src='https://api.mapbox.com/mapbox-gl-js/v2.15.0/mapbox-gl.js'; s.async=true; s.onload=function(){cb(!!window.mapboxgl);}; s.onerror=function(){cb(false);}; document.head.appendChild(s); setTimeout(function(){if(!window.mapboxgl)cb(false);},8000); } function bootMap(){ if(mapBooted)return; mapBooted=true; window.PuLocDebug=function(){ var o={mode:mapMode,ready:mapReady,zoom:mz}; try{ if(glMap){o.gl=true;o.styleLoaded=glMap.isStyleLoaded();o.layers=glMap.getStyle().layers.length;o.center=glMap.getCenter().toArray();o.tiles=glMap.areTilesLoaded();o.glState=glState;o.errs=(window.__puLocGLerr||[]).slice(-5);o.diag=(window.__puLocGLdiag||{}).samples||[];} }catch(e){o.err=String(e&&e.message||e);} return o; }; /* 先上高德高清路网图（立刻可见），再后台换成矢量底图（丝滑 + 高清文字） */ rasterInit(); if(mapMode==='none'){ mapMode='raster'; rasterSetCenter(pending.lat,pending.lng); baseBtn.textContent='路网图'; } if(window.__puLocForceRaster||!MAPBOX_TOKEN)return; var failAt=0; try{failAt=Number(localStorage.getItem('pu_vec_fail_at')||0);}catch(e){} if(Date.now()-failAt<10*60*1000){ return; } loadMapbox(function(ok){ if(!ok)return; pending=centerLL(); if(!buildGL()){ baseBtn.textContent='路网图'; } }); } function setCenter(lat,lng){ pending={lat:lat,lng:lng}; mapReady=true; if(mapMode==='gl'&&glMap){ glMap.jumpTo({center:[lng,lat]}); paintCoord(lat,lng); }else if(mapMode==='raster'){ rasterSetCenter(lat,lng); }else{ paintCoord(lat,lng); } } function centerLL(){ if(mapMode==='gl'&&glMap){ var c=glMap.getCenter(); return normLL(c.lat,c.lng); } var c=unproject(mwx,mwy,mz); return normLL(c.lat,c.lng); } function ensureMap(){ if(mapReady&&mapMode!=='none')return centerLL(); var s=st(); var la=s?Number(s.lat):32.2051; var ln=s?Number(s.lng):118.7172; if(!la||!ln){la=32.2051;ln=118.7172;} pending={lat:la,lng:ln}; bootMap(); setCenter(la,ln); return {lat:la,lng:ln}; } zin.addEventListener('click',function(e){ e.preventDefault();e.stopPropagation(); if(mapMode==='gl'&&glMap){glMap.zoomIn({duration:220});return;} mz=clampZ(mz+1);mwx*=2;mwy*=2;renderRaster(); }); zout.addEventListener('click',function(e){ e.preventDefault();e.stopPropagation(); if(mapMode==='gl'&&glMap){glMap.zoomOut({duration:220});return;} mz=clampZ(mz-1);mwx/=2;mwy/=2;renderRaster(); }); latIn.addEventListener('change',function(){var la=num(latIn.value),ln=num(lngIn.value);if(la!==null&&ln!==null)setCenter(la,ln);}); lngIn.addEventListener('change',function(){var la=num(latIn.value),ln=num(lngIn.value);if(la!==null&&ln!==null)setCenter(la,ln);}); window.addEventListener('resize',function(){ if(mapMode==='raster')renderRaster(); if(glMap){try{glMap.resize();}catch(e){}} }); baseBtn.addEventListener('click',function(e){e.preventDefault();e.stopPropagation(); if(mapMode==='gl'){ var c=centerLL(); pending=c; try{glMap.remove();}catch(err){} glMap=null; if(glHost&&glHost.parentNode)glHost.parentNode.removeChild(glHost); glHost=null; mapMode='raster'; mapTiles.style.display=''; rasterInit(); rasterSetCenter(c.lat,c.lng); baseBtn.textContent='路网图'; }else if(mapMode==='raster'){ var c2=centerLL(); pending=c2; buildGL(); }else{ mapTiles.style.display=''; } }); /* ---------- 预设 ---------- */ function presetScope(){ return signTarget?String(signTarget.id):'_free'; }
function paintPresets(){
var arr=[];
try{
if(PuLoc.presetsOf){arr=JSON.parse(PuLoc.presetsOf(presetScope())||'[]');}
else{arr=JSON.parse(PuLoc.presets()||'[]');}
}catch(e){arr=[];}
try{
var tt=document.getElementById('puPresetTitle');
if(tt)tt.textContent=signTarget?('「'+signTarget.name+'」的坐标预设（只对本活动生效）'):'通用预设';
}catch(e){} presetBox.innerHTML=''; if(!arr.length){presetBox.appendChild(el('small','fhint',signTarget?'这个活动还没有预设：拖好准星点「存为预设」，只对它生效':'还没有通用预设：把准星拖到地点后点「存为预设」'));return;} for(var i=0;i<arr.length;i++){ (function(idx,o){ var b=el('button','tool-btn',(o.n||'坐标')+' '+Number(o.lat).toFixed(5)+', '+Number(o.lng).toFixed(5)); b.type='button';b.style.fontSize='12.5px'; b.addEventListener('click',function(ev){ ev.preventDefault(); setCenter(o.lat,o.lng); PuLoc.saveTarget(o.lat,o.lng,o.n||''); nameIn.value=o.n||''; toast('已套用：'+(o.n||'坐标')); }); var del=el('button','tool-btn','×'); del.type='button';del.title='删除该预设'; del.style.cssText='padding:4px 8px;font-size:12px;color:#c93c2b'; del.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();try{if(PuLoc.delPresetOf){PuLoc.delPresetOf(presetScope(),idx);}else{PuLoc.delPreset(idx);}}catch(e){};setTimeout(paintPresets,150);}); var wrap=el('span'); wrap.style.cssText='display:inline-flex;align-items:center;gap:2px'; wrap.appendChild(b);wrap.appendChild(del); presetBox.appendChild(wrap); })(i,arr[i]); } } /* ---------- 签到 ---------- */ function post(path,body){ var s=session(); if(!s||!s.token)return Promise.reject(new Error('请先登录 PU++')); return fetch(API+path,{method:'POST',headers:{'Content-Type':'application/json',Authorization:'Bearer '+s.token+':'+(s.sid||'')},body:JSON.stringify(body),cache:'no-store'}).then(function(r){return r.json();}); } function pickList(j){ var d=j&&j.data;if(!d)return []; if(Array.isArray(d))return d; var keys=['list','data','rows','records','items','activityList']; for(var i=0;i<keys.length;i++){if(Array.isArray(d[keys[i]]))return d[keys[i]];} return []; } function idOf(o){return o&&(o.id||o.activityId||o.actId||o.eventId||'');} function nameOf(o){return o&&(o.name||o.title||o.activityName||o.eventName||'未命名活动');} function timeOf(o){ var s=o&&(o.startTime||o.beginTime||o.activityStartTime||o.startDate||''); if(!s)return ''; s=String(s); if(s.length>=16)return s.slice(0,16).replace('T',' '); return s; } function placeOf(o){return o&&(o.address||o.signPlace||o.place||o.location||'');} function typeOf(o){ var t=Number(o&&(o.signType!==undefined?o.signType:o.sign));if(!t)return ''; return ({1:'扫码签到',2:'扫码+定位',3:'外勤签到',4:'活动码定位'})[t]||''; } function doSign(aid,btn,after){ensureMap();var c=centerLL(),s=session();if(!s||!s.token){toast('请先登录');return;}var p={lat:c.lat,lng:c.lng,addr:(signTarget&&signTarget.addr)||''};if(btn){btn.disabled=true;btn.textContent='提交中';}function fin(j){var ok=!!(j&&Number(j.code)===0);if(btn){btn.disabled=false;btn.textContent=ok?'已签到':'定位签到';}toast(ok?'已签到':('未成功：'+String((j&&(j.msg||j.message))||'')));try{asLog((ok?'成功：':'失败：')+(ok?'该活动':String((j&&(j.msg||j.message))||'')),ok);}catch(e){}if(typeof after==='function')after(ok);}asSign(aid,p,s).then(fin).catch(function(e){fin({code:-1,msg:String(e)});});}
      /* ---------- 视图切换 ---------- */ function openLoc(){ if(!view)return; listView.hidden=true;mineView.hidden=true;view.hidden=false; tab.classList.add('active');tab.setAttribute('aria-selected','true'); document.querySelectorAll('[data-view]').forEach(function(b){b.classList.remove('active');b.setAttribute('aria-selected','false');}); ensureMap(); setTimeout(function(){ if(mapMode==='raster')renderRaster(); if(glMap){try{glMap.resize();}catch(e){}} },40); paintPresets();syncSignBar();asInit();asPaint();asOnLoad(); try{window.scrollTo({top:0,behavior:'smooth'});}catch(e){} } function closeLoc(){ if(!view||view.hidden)return; view.hidden=true; tab.classList.remove('active');tab.setAttribute('aria-selected','false'); } tab.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();ev.stopImmediatePropagation();openLoc();},true); bar.querySelectorAll('[data-view]').forEach(function(b){b.addEventListener('click',function(){closeLoc();},true);}); try{ var mo=new MutationObserver(function(){if(!listView.hidden||!mineView.hidden)closeLoc();}); mo.observe(listView,{attributes:true,attributeFilter:['hidden']}); mo.observe(mineView,{attributes:true,attributeFilter:['hidden']}); }catch(e){} /* ---------- 「我的报名」卡片上的「定位签到」 ---------- */
function mark(){
try{
var box=document.getElementById('mineResults');
if(!box)return;
var btns=box.querySelectorAll('.act-qr');
for(var i=0;i<btns.length;i++){
var c=btns[i];
if(c.classList&&c.classList.contains('puLocBtn'))continue;
var host=c.parentNode,d=0;
while(host&&host!==box&&d<5&&!/定位/.test(host.textContent||'')){host=host.parentNode;d++;}
if(!host||host===box)continue;
if(!/定位/.test(host.textContent||''))continue;
if(host.querySelector&&host.querySelector('.puLocBtn'))continue;
var nb=document.createElement('button');
nb.type='button';
nb.className='act-qr puLocBtn';
nb.textContent='定位签到';
nb.style.marginLeft='8px';
nb.setAttribute('data-aid',c.getAttribute('data-qr-id')||'');
nb.setAttribute('data-name',c.getAttribute('data-qr-name')||'');
nb.addEventListener('click',function(ev){
ev.preventDefault();ev.stopPropagation();
var hm=(host.textContent||'').match(/\u5730\u70b9[:\uff1a\s]*([^\n\uff08(]{2,24})/);
startSign(this.getAttribute('data-aid'),this.getAttribute('data-name'),hm?hm[1]:'');
},true);
if(c.parentNode)c.parentNode.insertBefore(nb,c.nextSibling);
}
}catch(e){}
}
try{['fKeyword','fKeywordExclude','fCreditMin','fCreditMax'].forEach(function(i){var e=document.getElementById(i);if(e&&e.closest('.f'))e.closest('.f').style.display='none';});document.querySelectorAll('.preset-bar').forEach(function(e){e.style.display='none';});}catch(e){}
mark(); try{var mo2=new MutationObserver(function(){mark();});mo2.observe(document.body,{childList:true,subtree:true});}catch(e){} 
/* ================= 自动签到（页面内执行，用页面自己的 token） ================= */
var AS_KEY='pu_auto_on';
var PU_PLAN_KEY='pu_auto_plan_v2';
var PU_DONE_KEY='pu_auto_done_v2';
var PU_LOG_KEY='pu_auto_log_v2';
var asCard=null,asStatusEl=null,asListEl=null,asBtn=null,asOffBtn=null,asPill=null,asBusy=false,asTimer=null,asLastMsg={},arrCount=0;
function asIsOn(){try{localStorage.setItem(AS_KEY,'1');}catch(e){}return true;}

function asTime(v){
if(v==null)return 0;
if(typeof v==='number')return v<1e12?v*1000:v;
var t=String(v).trim();
if(!t)return 0;
var n=Number(t);
if(!isNaN(n)&&t.length>=12)return n<1e12?n*1000:n;
var d=Date.parse(t.replace(' ','T').replace(/\//g,'-'));
if(!isNaN(d))return d;
d=Date.parse(t);
return isNaN(d)?0:d;
}
function asFmt(ms){
if(!ms)return '—';
var d=new Date(ms);
function p2(n){return n<10?('0'+n):(''+n);}
return (d.getMonth()+1)+'/'+d.getDate()+' '+p2(d.getHours())+':'+p2(d.getMinutes());
}
function asPlan(){try{return JSON.parse(localStorage.getItem(PU_PLAN_KEY)||'[]');}catch(e){return [];}}
function asDoneList(){try{var d=JSON.parse(localStorage.getItem(PU_DONE_KEY)||'[]').map(String);try{JSON.parse(PuLoc.autoSignStatus()||'{}').done.map(String).forEach(function(x){if(d.indexOf(x)<0)d.push(x);});}catch(e){}return d;}catch(e){return [];}}
function asMarkDone(id){
try{
var d=asDoneList();
if(d.indexOf(String(id))<0){d.push(String(id));localStorage.setItem(PU_DONE_KEY,JSON.stringify(d));}
}catch(e){}
}
function asLog(msg,ok){
try{
var arr=JSON.parse(localStorage.getItem(PU_LOG_KEY)||'[]');
arr.unshift({t:Date.now(),ok:!!ok,msg:msg});
localStorage.setItem(PU_LOG_KEY,JSON.stringify(arr.slice(0,20)));
}catch(e){}
}
function asVenue(b,x){
function num(v){var n=Number(v);return isNaN(n)?null:n;}
try{
var mine=[];
if(PuLoc.presetsOf)mine=JSON.parse(PuLoc.presetsOf(String(x.id))||'[]');
if(mine&&mine.length){
var p0=mine[0],la0=num(p0.lat),ln0=num(p0.lng);
if(la0!==null&&ln0!==null)return {lat:la0,lng:ln0,src:'活动预设「'+(p0.n||'未命名')+'」'};
}
}catch(e){}
var lat=null,lng=null;
['signLat','signLatitude','latitude','lat','activityLat','eventLat','geoLat'].some(function(k){var v=num(b&&b[k]);if(v!==null&&Math.abs(v)<=90){lat=v;return true;}return false;});
['signLng','signLongitude','longitude','lng','lon','activityLng','eventLng','geoLng'].some(function(k){var v=num(b&&b[k]);if(v!==null&&Math.abs(v)<=180){lng=v;return true;}return false;});
if(lat!==null&&lng!==null&&(lat||lng)){
var radius=num(b&&(b.signRadius||b.radius))||100;
if(radius>800)radius=800;
var off=Math.random()*radius*0.5,ang=Math.random()*Math.PI*2;
return {lat:lat+(off*Math.sin(ang))/111320,lng:lng+(off*Math.cos(ang))/(111320*Math.cos(lat*Math.PI/180)||111320),src:'活动坐标+半径偏移'};
}
try{
var g=JSON.parse((PuLoc.presets?PuLoc.presets():'[]')||'[]');
if(g&&g.length)return {lat:Number(g[0].lat),lng:Number(g[0].lng),src:'通用预设「'+(g[0].n||'未命名')+'」'};
}catch(e){}
var c=centerLL();
if(c&&c.lat&&c.lng)return {lat:c.lat,lng:c.lng,src:'当前地图选点（该活动没预设）'};
return null;
}
function asHeaders(){
var s=session();
return {'Content-Type':'application/json',Authorization:'Bearer '+s.token+':'+(s.sid||'')};
}
function asOne(x,s){
var hasPreset=false;
try{
var pv=JSON.parse((PuLoc.presetsOf?PuLoc.presetsOf(String(x.id)):'[]')||'[]');
hasPreset=!!(pv&&pv.length);
}catch(e){}
return fetch(API+'/apis/activity/info',{method:'POST',headers:asHeaders(),body:JSON.stringify({id:x.id}),cache:'no-store'})
.then(function(r){return r.json();})
.then(function(j){
var b=(j&&j.data&&(j.data.baseInfo||j.data))||{};
var signType=Number(b.signType||x.signType||0);
if(signType!==2&&signType!==4&&!hasPreset)return null;
var start=asTime(b.startTime||x.startTime)||(Date.now()+60000);
var ahead=Number(b.canSignInTime!=null?b.canSignInTime:b.advanceSignTime);
if(isNaN(ahead)||ahead<0)ahead=0;
var end=asTime(b.endTime||x.endTime);
var geo=asVenue(b,x);
if(!geo)return null;
return {id:String(x.id),name:b.name||x.name||('活动 '+x.id),openAt:start-ahead*60000,closeAt:end||(start+90*60000),lat:geo.lat,lng:geo.lng,src:geo.src,addr:placeOf(b)||placeOf(x)||''};
})
.catch(function(e){
if(!hasPreset)return null;
try{
var g2=asVenue({},x);
if(!g2)return null;
var st2=asTime(x.startTime)||(Date.now()+60000);
return {id:String(x.id),name:x.name||('活动 '+x.id),openAt:st2,closeAt:st2+90*60000,lat:g2.lat,lng:g2.lng,src:g2.src,addr:placeOf(x)||''};
}catch(e2){return null;}
});
}
/* ---- 真正执行：在页面里 fetch，token/cookie 与页面完全一致 ---- */
function asSign(aid,p,s){
var B=JSON.stringify({activityId:(isNaN(Number(aid))?aid:Number(aid)),latitude:Number(p.lat),longitude:Number(p.lng),signInAddress:String(p.addr||"")});
var F=function(){return fetch(API+'/apis/activity/signInGps',{method:'POST',headers:{'Content-Type':'application/json',Authorization:'Bearer '+s.token+':'+(s.sid||'')},body:B,cache:'no-store'}).then(function(r){return r.json();});};
if(window.PuSign)return Promise.resolve(PuSign(aid,p.lat,p.lng,p.addr||'')).then(function(j){if(j&&Number(j.code)===0)return j;return F();});
return F();
}
function asPickId(id){return /^\d+$/.test(String(id))?Number(id):String(id);}
function asRunTick(force){
try{
var plan=asPlan(),done=asDoneList(),s=session();
if(!plan.length)return;
if(!s||!s.token){return;}
var now=Date.now();
for(var i=0;i<plan.length;i++){
(function(p){
var id=String(p.id);
if(done.indexOf(id)>=0)return;
if(!force&&now<Number(p.openAt))return;
if(Number(p.closeAt)&&now>Number(p.closeAt)+300000)return;
var first=asPickId(id);
asSign(first,p,s).then(function(j){
if(j&&Number(j.code)!==0){
var alt=(typeof first==='number')?String(id):(!isNaN(Number(id))?Number(id):first);
return asSign(alt,p,s).then(function(k){
if(k&&Number(k.code)===0)return k;
var m1=(j&&(j.msg||j.message))||('代码 '+(j&&j.code));
var m2=(k&&(k.msg||k.message))||('代码 '+(k&&k.code));
return {code:(k&&k.code)||-1,msg:m1+' / '+m2};
});
}
return j;
}).then(function(j){
var code=j&&Number(j.code);
if(code===0){
asMarkDone(id);
asLog('已自动签到：'+(p.name||id),true);
try{PuLoc.notifyAutoDone(p.name||id,Number(p.lat).toFixed(6)+', '+Number(p.lng).toFixed(6));}catch(e){}
asPaint();
}else{
var msg=(j&&(j.msg||j.message))||('代码 '+(j&&j.code));
if(asLastMsg[id]!==msg){
asLastMsg[id]=msg;
asLog('未成功（'+(p.name||id)+'）：'+msg,false);
try{PuLoc.notifyAutoFail(p.name||id,msg);}catch(e){}

}
asPaint();
}
}).catch(function(e){
asLog('请求异常：'+(e&&e.message?e.message:e),false);
});
})(plan[i]);
}
}catch(e){}
}
function asPendingList(){
var plan=asPlan(),done=asDoneList(),now=Date.now(),out=[];
for(var i=0;i<plan.length;i++){
var p=plan[i],id=String(p.id);
if(done.indexOf(id)>=0)continue;
if(exHas(id))continue;
var open=Number(p.openAt)||0,close=Number(p.closeAt)||0;
/* 结束时间已过（含 5 分钟宽限）就从队列剔除 */
if(close&&now>close+300000)continue;
out.push(p);
}
return out;
}
/* 把已结束的活动从计划里永久摘掉，避免一直挂在那儿 */
function asPrunePlan(){
try{
var plan=asPlan(),now=Date.now(),keep=[],removed=0;
for(var i=0;i<plan.length;i++){
var p=plan[i],close=Number(p.closeAt)||0;
if(close&&now>close+300000){removed++;continue;}
if(exHas(p.id)){removed++;continue;}
keep.push(p);
}
if(removed){
localStorage.setItem(PU_PLAN_KEY,JSON.stringify(keep));
asLog('已移除 '+removed+' 个已结束的活动',false);
}
}catch(e){}
}
function asInWindow(){
var now=Date.now();
var list=asPendingList();
for(var i=0;i<list.length;i++){
var p=list[i],open=Number(p.openAt)||0,close=Number(p.closeAt)||0;
if(now>=open&&(!close||now<=close+300000))return true;
}
return false;
}
function asNextOpen(){
var now=Date.now(),best=0,list=asPendingList();
for(var i=0;i<list.length;i++){
var open=Number(list[i].openAt)||0;
if(open>now&&(best===0||open<best))best=open;
}
return best;
}
/* 只在窗口内动作：窗口外不请求、不弹通知、不刷新界面 */
function asSchedule(){
if(asTimer){clearTimeout(asTimer);asTimer=null;}
try{
/* 固定开启：无关闭判断 */
if(asInWindow()){
asRunTick();
asTimer=setTimeout(asSchedule,45000);
return;
}
var next=asNextOpen();
if(!next)return;
try{PuLoc.scheduleAt(next);}catch(e){}
var wait=Math.max(8000,next-Date.now()+3000);
if(wait>2000000000)wait=2000000000;
asTimer=setTimeout(asSchedule,wait);
}catch(e){}
}
function asStartTick(){ asSchedule(); }
function asBuild(){
var s=session();
if(!s||!s.token){toast('请先登录 PU++');return;}
if(asBusy)return;
asBusy=true;
if(asStatusEl)asStatusEl.textContent='读取中…';
if(asBtn)asBtn.disabled=true;
fetch(API+'/apis/activity/myList',{method:'POST',headers:asHeaders(),body:JSON.stringify({page:1,limit:100,type:2}),cache:'no-store'})
.then(function(r){return r.json();}).then(function(j){
if(j&&Number(j.code)===401)throw new Error('登录过期，请重登');
arrCount=0;
var arr=(j&&j.data&&(Array.isArray(j.data.list)?j.data.list:(Array.isArray(j.data)?j.data:[])))||[];
arrCount=arr.length;
if(!arr.length)throw new Error('没读到报名');
var done=asDoneList();
var todo=arr.filter(function(x){return done.indexOf(String(x.id))<0&&!exHas(x.id);});
if(!todo.length)throw new Error('都已签到');
return Promise.all(todo.slice(0,30).map(function(x){return asOne(x,s);}));
}).then(function(list){
var plan=(list||[]).filter(Boolean);
if(!plan.length)throw new Error('报名 '+arrCount+' 个都缺定位或预设');
localStorage.setItem(PU_PLAN_KEY,JSON.stringify(plan));
localStorage.setItem(AS_KEY,'1');
try{PuLoc.armAutoSign(JSON.stringify(plan),s.token,s.sid||'');}catch(e){}
asStartTick();
toast('已开启：'+plan.length+' 个活动');
asRunTick();
asPaint();
}).catch(function(e){
if(asStatusEl)asStatusEl.textContent='失败：'+(e&&e.message?e.message:e);
toast('失败：'+(e&&e.message?e.message:e));
}).then(function(){asBusy=false;if(asBtn)asBtn.disabled=false;});
}


function asToggle(){
 try{
  if(asBusy)return;
  asBuild();
 }catch(e){}
}
/* 关闭入口已移除：这里只做“重新扫描队列”，自动签到始终保持开启 */
function asRefreshQueue(){asToggle();}


var EXK='pu_auto_exclude';
function exList(){try{return JSON.parse(localStorage.getItem(EXK)||'[]').map(String);}catch(e){return [];}}
function exHas(id){return exList().indexOf(String(id))>=0;}
function exAdd(id,nm){
try{
var a=exList();id=String(id);
if(a.indexOf(id)<0)a.push(id);
localStorage.setItem(EXK,JSON.stringify(a));
}catch(e){}
}
function exDel(id){
try{
var a=exList().filter(function(x){return x!==String(id);});
localStorage.setItem(EXK,JSON.stringify(a));
}catch(e){}
}
function exClear(){try{localStorage.setItem(EXK,'[]');}catch(e){}}
function asPaint(){
if(!asBtn)return;
try{asPrunePlan();}catch(e){}
if(asBtn){
  asBtn.textContent=asBusy?'扫描…':'重扫队列';
  asBtn.style.background='#1f8a4c';
asBtn.style.color='#fff';
}
try{
var pl=document.getElementById('puAutoPill');
if(pl){
  pl.textContent='运行中';
  pl.style.background='#e8f5ec';
  pl.style.color='#1f8a4c';
}
}catch(e){}
var plan=asPlan(),done=asDoneList();
var logs=[];try{logs=JSON.parse(localStorage.getItem(PU_LOG_KEY)||'[]');}catch(e){}
var left=plan.filter(function(p){return done.indexOf(String(p.id))<0;});
if(asStatusEl){
var lines=[];
  lines.push('已开·队列 '+left.length+' 个待签');
if(logs.length)lines.push(logs[0].msg+'（'+asFmt(logs[0].t)+'）');
  try{var la=localStorage.getItem('pu_auto_last');if(la&&la.indexOf('已关闭')!==0)lines.push('上次：'+la);}catch(e){}
asStatusEl.textContent=lines.join('\n');
asStatusEl.style.color='#7a756d';
}
try{
var exbox=document.getElementById('puExBox');
if(!exbox){
exbox=el('div');exbox.id='puExBox';
exbox.style.cssText='font-size:11.5px;color:#a0522d;margin-top:6px';
asCard.insertBefore(exbox,asListEl);
}
var ex=exList();
if(ex.length){
exbox.innerHTML='';
var tx=el('span',null,'排除 '+ex.length+' 个：');
exbox.appendChild(tx);
var rb=el('button',null,'全部恢复');
rb.type='button';
rb.style.cssText='margin-left:6px;border:1px solid #e8e3da;background:#fff;border-radius:8px;font-size:11px;padding:2px 8px;color:#1f8a4c';
rb.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();exClear();toast('已恢复');asPaint();},true);
exbox.appendChild(rb);
}else{exbox.textContent='';}
}catch(e){}
if(!asListEl)return;
asListEl.innerHTML='';
if(!left.length){
var em=el('div',null,'队列空');
em.style.cssText='font-size:11.5px;color:#7a756d;padding:6px 0';
asListEl.appendChild(em);
return;
}
for(var i=0;i<left.length;i++){
(function(o){
var row=el('div');
row.style.cssText='padding:8px 0;border-top:1px solid #f1eee8;font-size:12px;line-height:1.5';
var t1=el('div',null,'⏳ '+(o.name||o.id));
t1.style.cssText='font-weight:700;color:#22201d';
row.appendChild(t1);
var t2=el('div',null,'窗口 '+asFmt(o.openAt)+' → '+asFmt(o.closeAt)+' · '+Number(o.lat).toFixed(5)+', '+Number(o.lng).toFixed(5)+(o.src?('（'+o.src+'）'):''));
t2.style.cssText='color:#7a756d';
row.appendChild(t2);
var xb=el('button',null,'排除');
xb.type='button';
xb.style.cssText='margin-top:4px;border:1px solid #e8e3da;background:#f7f6f3;color:#a0522d;border-radius:8px;font-size:11.5px;padding:3px 9px';
xb.addEventListener('click',function(ev){
ev.preventDefault();ev.stopPropagation();
exAdd(o.id,o.name);
try{var p2=asPlan().filter(function(q){return String(q.id)!==String(o.id);});localStorage.setItem(PU_PLAN_KEY,JSON.stringify(p2));}catch(e){}
toast('已排除');
asPaint();
},true);
row.appendChild(xb);
asListEl.appendChild(row);
})(left[i]);
}
}
function asInit(){
if(asCard||typeof form==='undefined'||!form)return;
asCard=el('div');
asCard.id='puAutoCard';
asCard.style.cssText='margin:4px 0 16px;padding:12px 12px 8px;border-radius:12px;background:#fff;border:1px solid #e8e3da';
var top=el('div');
top.style.cssText='display:flex;align-items:center;justify-content:space-between;gap:8px';
var tl=el('div',null,'自动签到');
tl.style.cssText='font-size:13px;font-weight:700;color:#22201d';
 var pill=el('span',null,'运行中');
pill.id='puAutoPill';
pill.style.cssText='flex:none;font-size:11px;font-weight:700;padding:3px 8px;border-radius:99px;background:#f1eee8;color:#7a756d';
tl.appendChild(pill);
top.appendChild(tl);
asCard.appendChild(top);
 asBtn=el('button',null,'重新扫描签到队列');
asBtn.type='button';
asBtn.id='puAutoRefresh';
asBtn.style.cssText='display:block;width:100%;margin-top:12px;border:0;border-radius:10px;background:#1f8a4c;color:#fff;font-weight:700;font-size:13.5px;padding:11px 12px';
asStatusEl=el('div');
asStatusEl.style.cssText='font-size:11.5px;color:#7a756d;line-height:1.6;margin-top:6px;white-space:pre-wrap';
asCard.appendChild(asStatusEl);
asListEl=el('div');
asListEl.style.cssText='margin-top:6px';
asCard.appendChild(asListEl);
var row2=el('div');
row2.style.cssText='display:flex;gap:6px;margin-top:8px';
var keepBtn=el('button','tool-btn','保活设置');
keepBtn.type='button';
keepBtn.style.cssText='flex:1;font-size:12px;padding:7px 10px';
keepBtn.addEventListener('click',function(ev){ev.preventDefault();try{if(PuLoc.requestKeepAlive)PuLoc.requestKeepAlive();toast('允许忽略电池优化');}catch(e){}});
var runBtn=el('button','tool-btn','立即执行');
runBtn.type='button';
runBtn.style.cssText='flex:1;font-size:12px;padding:7px 10px';
runBtn.addEventListener('click',function(ev){ev.preventDefault();asRunTick(1);toast('已提交');setTimeout(asPaint,1500);});
row2.appendChild(keepBtn);row2.appendChild(runBtn);
asCard.appendChild(row2);
var hint=el('div','hint');
hint.style.cssText='font-size:11px;margin-top:6px';
 hint.textContent='默认开启；到点用登录态提交，结果走通知栏。';
asCard.appendChild(hint);
asCard.appendChild(asBtn);
form.appendChild(asCard);
 asBtn.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();asToggle();});
asPaint();
}
setInterval(function(){
try{
if(!asBtn)return;
  var want=asBusy?'正在扫描…':'重新扫描签到队列';
if(asBtn.textContent!==want)asPaint();
}catch(e){}
},2000);

function asOnLoad(){
 try{ asIsOn(); }catch(e){}
 try{ asStartTick(); }catch(e){}
 try{ asPaint(); }catch(e){}
 try{ var la0=localStorage.getItem('pu_auto_last'); if(la0&&la0.indexOf('已关闭')===0)localStorage.removeItem('pu_auto_last'); }catch(e){}
 try{ if(!asPlan().length){ setTimeout(function(){ try{ if(session()&&!asPlan().length)asBuild(); }catch(e){} },1500); } }catch(e){}
}

/* ---------- 抓取页面正在用的 Bearer，交给后台，避免用了过期 token ---------- */
(function(){
try{
if(window.__puTokenHook)return;
window.__puTokenHook=true;
var of=window.fetch;
window.fetch=function(u,o){
try{
var h=(o&&o.headers)||{};
var a=h.Authorization||h.authorization||((h.get&&h.get('Authorization'))||'');
if(a&&String(a).indexOf('Bearer ')===0){
var t=String(a).slice(7);
var i=t.lastIndexOf(':');
if(i>0&&PuLoc&&PuLoc.setLiveToken){
try{PuLoc.setLiveToken(t.slice(0,i),t.slice(i+1));}catch(e){}
}
}
}catch(e){}
return of.apply(window,arguments);
};
}catch(e){}
})();

/* 开关坐标兜底已随关闭入口一并移除 */


var CS='border:1px solid #e8e3da;border-radius:10px;';
function srSet(k){var f=document.getElementById('fKeyword');if(!f)return false;f.value=k;try{localStorage.setItem('pu_ls_kw',k);f.dispatchEvent(new Event('input',{bubbles:true}));}catch(e){}return true;}
function srInit(){
var vw=document.getElementById('viewList');
if(!vw||document.getElementById('puSearchBar'))return;
try{var lk=localStorage.getItem('pu_ls_kw'),f0=document.getElementById('fKeyword');if(lk){if(f0&&f0.value===lk){f0.value='';f0.dispatchEvent(new Event('input',{bubbles:true}));}localStorage.removeItem('pu_ls_kw');}}catch(e){}
var bar=document.createElement('div');bar.id='puSearchBar';bar.style.cssText='display:flex;gap:6px;margin:8px 0 4px';
var inp=document.createElement('input');inp.id='puQ';inp.type='search';inp.placeholder='搜索活动';
inp.style.cssText=CS+'flex:1;padding:9px;font-size:13px';
var b1=document.createElement('button');b1.type='button';b1.textContent='搜索';b1.style.cssText=CS+'border:0;background:#1f8a4c;color:#fff;font-weight:700;padding:0 12px';
function go(){var k=inp.value.trim();if(srSet(k))toast(k?('搜索：'+k):'已清除搜索');}
b1.addEventListener('click',function(e){e.preventDefault();e.stopPropagation();go();},true);
inp.addEventListener('keydown',function(e){if(e.key==='Enter'){e.preventDefault();go();}},true);
bar.appendChild(inp);bar.appendChild(b1);
vw.insertBefore(bar,vw.firstChild);
}
try{setInterval(srInit,1500);}catch(e){}
try{var z0=asPendingList(),s0=session();if(z0.length&&PuLoc.armAutoSignQuiet)PuLoc.armAutoSignQuiet(JSON.stringify(z0),s0&&s0.token||'',s0&&s0.sid||'');}catch(e){}
try{asStartTick();}catch(e){}
}catch(e){}})();

