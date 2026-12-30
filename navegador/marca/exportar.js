const {chromium}=require('playwright');const fs=require('fs');const O='/mnt/project-files/bocetos-tv/navegador-0.2/';
let u=0;
// Cada marca: fondo + dibujo en 512x512
const M={
cumbre:{t:'Cumbre',d:'La flecha del puntero es también una montaña',
 bg:i=>`<linearGradient id=b${i} x1=0 y1=0 x2=.6 y2=1><stop stop-color="#7AA2FF"/><stop offset=.55 stop-color="#3F68F2"/><stop offset=1 stop-color="#2538B0"/></linearGradient>`,
 g:i=>`<defs><linearGradient id=c${i} x1=0 y1=0 x2=0 y2=1><stop stop-color="#C9D8FF"/><stop offset=1 stop-color="#86A6FF"/></linearGradient><linearGradient id=e${i} x1=0 y1=0 x2=0 y2=1><stop stop-color="#FFFFFF" stop-opacity=.75 /><stop offset=1 stop-color="#FFFFFF" stop-opacity=.3 /></linearGradient></defs>
 <defs><mask id=m${i}><path d="M236 104L102 398 236 336 370 398Z" fill="#fff" stroke="#fff" stroke-width=22 stroke-linejoin=round /></mask><mask id=n${i}><rect width=512 height=512 fill="#fff"/><path d="M236 104L102 398 236 336 370 398Z" fill="#000" stroke="#000" stroke-width=46 stroke-linejoin=round /></mask></defs>
 <g opacity=".5" mask="url(#n${i})"><path d="M350 216L436 398 350 360 300 380Z" fill="#fff" stroke="#fff" stroke-width=20 stroke-linejoin=round /></g>
 <g mask="url(#m${i})"><rect width=236 height=512 fill="#fff"/><rect x=236 width=276 height=512 fill="url(#c${i})"/></g>`,mono:null},
ene:{t:'N de norte',d:'Una N plegada; su diagonal es la aguja de una brújula',
 bg:i=>`<linearGradient id=b${i} x1=0 y1=0 x2=1 y2=1><stop stop-color="#1D2433"/><stop offset=1 stop-color="#0D1017"/></linearGradient>`,
 g:i=>`<defs><linearGradient id=c${i} x1=0 y1=0 x2=0 y2=1><stop stop-color="#3C5FE0"/><stop offset=1 stop-color="#6D9BFF"/></linearGradient><linearGradient id=e${i} x1=0 y1=0 x2=0 y2=1><stop stop-color="#6D9BFF"/><stop offset=1 stop-color="#3350C9"/></linearGradient><linearGradient id=f${i} x1=0 y1=0 x2=1 y2=1><stop stop-color="#FFFFFF"/><stop offset=1 stop-color="#BFD2FF"/></linearGradient></defs>
 <path d="M124 128V384Q124 396 136 396H188Q200 396 200 384V232Z" fill="url(#c${i})"/>
 <path d="M388 384V128Q388 116 376 116H324Q312 116 312 128V280Z" fill="url(#e${i})"/>
 <path d="M136 116H190Q198 116 203 123L386 380Q392 396 376 396H322Q314 396 309 389L126 132Q120 116 136 116Z" fill="url(#f${i})"/>`,
 mono:`<path d="M124 160V384Q124 396 136 396H188Q200 396 200 384V266Z" fill="#fff" opacity=.55 /><path d="M388 352V128Q388 116 376 116H324Q312 116 312 128V246Z" fill="#fff" opacity=.55 /><path d="M136 116H190Q198 116 203 123L386 380Q392 396 376 396H322Q314 396 309 389L126 132Q120 116 136 116Z" fill="#fff"/>`},
mundo:{t:'Mundo en pantalla',d:'El globo de la web con forma de TV, y el puntero',
 bg:i=>`<linearGradient id=b${i} x1=0 y1=0 x2=1 y2=1><stop stop-color="#31D0C6"/><stop offset=.5 stop-color="#3A7BF6"/><stop offset=1 stop-color="#4A3BD8"/></linearGradient>`,
 g:i=>`<g fill=none stroke="#fff" stroke-width=22 stroke-linecap=round stroke-linejoin=round><path d="M286 372H150Q92 372 92 314V178Q92 120 150 120H362Q420 120 420 178V256"/><path d="M96 246H290" opacity=.9 /><path d="M256 122Q186 184 186 246T244 368M256 122Q316 176 325 236"/></g><path d="M300 262L432 312Q446 319 431 326L378 346 356 400Q349 415 342 400L290 274Q286 258 300 262Z" fill="#fff" stroke="#fff" stroke-width=8 stroke-linejoin=round />`,mono:null}};
const R=(k,px,r=.235,mono)=>{const i=++u,m=M[k];return `<svg width=${px} height=${px} viewBox="0 0 512 512" style="flex:none;border-radius:${px*r}px;${px>150?'box-shadow:0 24px 60px #0008, inset 0 0 0 1px #fff2':''}"><defs>${m.bg(i)}</defs><rect width=512 height=512 fill="${mono?'#2b2e36':`url(#b${i})`}"/>${mono&&m.mono?m.mono:m.g(i)}</svg>`};
const banner=(k,w)=>{const i=++u,m=M[k];const s=w/320;return `<div style="width:${w}px;height:${w*9/16}px;border-radius:${14*s}px;overflow:hidden;position:relative;display:flex;align-items:center;justify-content:center;gap:${10*s}px;box-shadow:0 0 0 ${3*s+1}px #fff,0 16px 34px #000a"><svg class=a width=100% height=100% style="inset:0;position:absolute"><defs>${m.bg(i)}</defs><rect width=100% height=100% fill="url(#b${i})"/></svg><svg style="position:relative;flex:none" width=${88*s} height=${88*s} viewBox="76 80 380 340">${m.g(i+900)}</svg><span style="position:relative;font:800 ${35*s}px Inter;letter-spacing:-.035em;color:#fff;white-space:nowrap">Navegador</span></div>`};
const otro=(c,t,w)=>`<div style="width:${w}px;height:${w*9/16}px;border-radius:10px;background:${c};display:flex;align-items:center;justify-content:center;font:700 15px Inter;color:#fff9">${t}</div>`;
const fila=(k,n,rec)=>`<div style="display:flex;align-items:center;height:330px;padding:0 48px;gap:44px;position:relative;${n?'border-top:1px solid #ffffff14':''}">
${R(k,232)}<div style="width:250px"><div style="font:800 30px Inter;letter-spacing:-.03em">${m=M[k].t}</div><div style="font:500 16px/1.4 Inter;color:#aab0be;margin-top:10px">${M[k].d}</div><div style="display:flex;gap:14px;align-items:center;margin-top:22px">${R(k,64)}${R(k,40)}${R(k,24)}${R(k,40,.235,1)}</div></div>
<div style="flex:1;height:176px;border-radius:26px;background:#14161db8;border:1px solid #ffffff1f;display:flex;align-items:center;justify-content:space-between;padding:0 24px">${otro('#23262e','App',112)}${banner(k,226)}${otro('#23262e','App',112)}</div></div>`;
let m;

const RES='/home/user/tv-os/navegador/src/main/res/';
(async()=>{const b=await chromium.launch();const p=await b.newPage();
const tiro=async(w,h,html,f)=>{fs.mkdirSync(require('path').dirname(RES+f),{recursive:true});await p.setViewportSize({width:w,height:h});await p.setContent('<!doctype html><style>*{margin:0}svg{display:block}</style>'+html);await p.screenshot({path:RES+f,omitBackground:true})};
for(const [d,n] of [['xhdpi',96],['xxhdpi',144],['xxxhdpi',192]])await tiro(n,n,R('cumbre',n).replace(/box-shadow:[^"]*"/,'"'),`mipmap-${d}/ic_launcher.png`);
// Capa para iconos adaptables: el dibujo ocupa la zona segura (66 de 108).
await tiro(432,432,`<svg width=432 height=432 viewBox="0 0 512 512"><g transform="translate(256 262) scale(.72) translate(-268 -251)">${M.cumbre.g(7000)}</g></svg>`,'drawable-xxxhdpi/ic_frente.png');
await tiro(640,360,banner('cumbre',640).replace(/border-radius:[\d.]+px;overflow/,'overflow').replace(/box-shadow:[^"]*"/,'"'),'drawable-xhdpi/banner.png');
await b.close()})();