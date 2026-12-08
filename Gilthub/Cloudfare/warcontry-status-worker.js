const ALLOWED_ORIGINS = ["https://play-warcontry.com","https://www.play-warcontry.com"];
const SERVICES = [
 {id:"minecraft",name:"Serveur Minecraft",description:"Connexion au serveur de jeu"},
 {id:"website",name:"Site Internet",description:"play-warcontry.com"},
 {id:"accounts",name:"Worker des comptes",description:"Connexion et authentification"},
 {id:"votes",name:"Worker des votes",description:"Votes et récompenses"}
];
const ALERT_RECIPIENTS = ["matteo.konigsmann@gmail.com","mr.mystermm@gmail.com"];
const json=(data,status=200,headers={})=>new Response(JSON.stringify(data),{status,headers:{"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store",...headers}});
function cors(request){const origin=request.headers.get("Origin")||"";return ALLOWED_ORIGINS.includes(origin)?{"Access-Control-Allow-Origin":origin,"Access-Control-Allow-Methods":"GET,POST,DELETE,OPTIONS","Access-Control-Allow-Headers":"Content-Type,Authorization","Vary":"Origin"}:{};}
async function probe(url,options={},fetcher=fetch){try{const response=await fetcher(url,{headers:{"Cache-Control":"no-cache","User-Agent":"WarContryStatusBot/1.0 (https://play-warcontry.com)"},signal:AbortSignal.timeout(8000)});const accepted=options.accept401&&response.status===401;return {ok:response.ok||accepted,status:response.status,detail:accepted?"HTTP 401 · Authentification requise (normal)":"HTTP "+response.status};}catch(e){return {ok:false,detail:"Délai dépassé ou service inaccessible"};}}
async function probeMinecraft(){try{const response=await fetch("https://api.mcsrvstat.us/3/play-warcontry.fr",{headers:{"Cache-Control":"no-cache","User-Agent":"WarContryStatusBot/1.0 (https://play-warcontry.com)"},signal:AbortSignal.timeout(10000)});if(!response.ok)return {ok:false,status:response.status,detail:"Service de vérification indisponible (HTTP "+response.status+")"};const data=await response.json();return {ok:data.online===true,detail:data.online===true?"En ligne · "+(data.players?.online??0)+" joueur(s) connecté(s)":"Serveur hors ligne ou inaccessible"};}catch(e){return {ok:false,detail:"Vérification Minecraft impossible"};}}
async function getIncidents(env){try{return JSON.parse(await env.STATUS_KV.get("incidents")||"[]");}catch{return [];}}
async function getOverrides(env){try{return JSON.parse(await env.STATUS_KV.get("overrides")||"{}");}catch{return {};}}
async function getMaintenances(env){try{return JSON.parse(await env.STATUS_KV.get("maintenance_schedule")||"[]");}catch{return [];}}
function maintenanceFor(list,service,now=Date.now()){return list.find(m=>(m.scope==="all"||m.scope===service)&&Date.parse(m.startAt)<=now&&Date.parse(m.endAt)>now)||null;}
async function getChecks(env){
 const [mc,site,accounts,votes]=await Promise.all([
  probeMinecraft(),
  probe("https://play-warcontry.com/"),
  probe("https://warcontry-accounts.mr-mystermm.workers.dev/me",{accept401:true},(url,init)=>env.ACCOUNTS.fetch(url,init)),
  probe("https://warcontry-votes.mr-mystermm.workers.dev/leaderboard",{},(url,init)=>env.VOTES.fetch(url,init))
 ]);
 return {minecraft:mc,website:site,accounts,votes};
}
async function sendDiscord(env,message,mentionAdmins=false){
 if(!env.STATUS_DISCORD_WEBHOOK)return false;
 const roleId="1508529353338650837";
 const content=mentionAdmins?"<@&"+roleId+">\\n"+message:message;
 const allowed_mentions=mentionAdmins?{parse:[],roles:[roleId]}:{parse:[]};
 try{const r=await fetch(env.STATUS_DISCORD_WEBHOOK,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({content,allowed_mentions}),signal:AbortSignal.timeout(8000)});return r.ok;}catch{return false;}
}
async function sendEmail(env,subject,message){
 if(!env.BREVO_API_KEY)return false;
 try{const r=await fetch("https://api.brevo.com/v3/smtp/email",{method:"POST",headers:{"api-key":env.BREVO_API_KEY,"Content-Type":"application/json","Accept":"application/json"},body:JSON.stringify({sender:{name:"War Contry",email:"noreply@play-warcontry.com"},to:ALERT_RECIPIENTS.map(email=>({email})),subject,textContent:message}),signal:AbortSignal.timeout(10000)});return r.ok;}catch{return false;}
}
async function notify(env,service,recovered,detail,alreadySent={}){
 const title=recovered?"🟢 Service rétabli":"🔴 Panne détectée";
 const message=title+" — "+service.name+"\n"+detail+"\\nWar Contry · https://play-warcontry.com/statut";
 const subject=(recovered?"[War Contry] Service rétabli : ":"[War Contry] Panne : ")+service.name;
 const [discord,email]=await Promise.all([alreadySent.discord?Promise.resolve(true):sendDiscord(env,message,!recovered),alreadySent.email?Promise.resolve(true):sendEmail(env,subject,message)]);
 return {discord,email};
}
async function monitor(env){
 if(!env.STATUS_KV)return;
 const [checks,overrides,maintenances]=await Promise.all([getChecks(env),getOverrides(env),getMaintenances(env)]);
 let states={};try{states=JSON.parse(await env.STATUS_KV.get("alert_states")||"{}");}catch{}
 for(const service of SERVICES){
  const check=checks[service.id],override=overrides[service.id],planned=maintenanceFor(maintenances,service.id);
  if(planned||override?.status==="maintenance"){if(!states[service.id])states[service.id]={failureCount:0,alerted:false};states[service.id].failureCount=0;continue;}
  const healthy=override?override.status==="operational":check.ok;
  const detail=override?.message||check.detail;
  const state=states[service.id]||{failureCount:0,alerted:false};
  if(!healthy){
   state.recoverySent={discord:false,email:false};
   state.failureCount=(state.failureCount||0)+1;
   if(state.failureCount>=2){
    state.alerted=true;
    state.outageSent=state.outageSent||{discord:false,email:false};
    const sent=await notify(env,service,false,detail,state.outageSent);
    state.outageSent.discord=state.outageSent.discord||sent.discord;
    state.outageSent.email=state.outageSent.email||sent.email;
   }
  }else{
   state.failureCount=0;
   if(state.alerted){
    state.recoverySent=state.recoverySent||{discord:false,email:false};
    const sent=await notify(env,service,true,"Le service répond de nouveau correctement.",state.recoverySent);
    state.recoverySent.discord=state.recoverySent.discord||sent.discord;
    state.recoverySent.email=state.recoverySent.email||sent.email;
    if(state.recoverySent.discord&&state.recoverySent.email){state.alerted=false;state.outageSent={discord:false,email:false};state.recoverySent={discord:false,email:false};}
   }else{
    state.outageSent={discord:false,email:false};
   }
  }
  states[service.id]=state;
 }
 await env.STATUS_KV.put("alert_states",JSON.stringify(states));
}
async function handle(request,env){
 const headers=cors(request);
 if(request.method==="OPTIONS")return new Response(null,{status:204,headers});
 const url=new URL(request.url);
 if(url.pathname==="/health")return json({ok:true,service:"warcontry-status"},200,headers);
 if(url.pathname==="/status"&&request.method==="GET"){
  const [checks,overrides,maintenances]=await Promise.all([getChecks(env),getOverrides(env),getMaintenances(env)]);
  const now=Date.now();
  const services=SERVICES.map(s=>{const check=checks[s.id];const override=overrides[s.id];const planned=maintenanceFor(maintenances,s.id,now);return {...s,status:planned?"maintenance":override?.status||(check.ok?"operational":check.status===404?"degraded":"outage"),detail:planned?(planned.message||"Maintenance planifiée · fin estimée : "+new Date(planned.endAt).toLocaleString("fr-FR")):override?.message||check.detail,manual:Boolean(override),maintenance:planned?{title:planned.title,startAt:planned.startAt,endAt:planned.endAt}:null};});
  const upcoming=maintenances.filter(m=>Date.parse(m.endAt)>now).sort((a,b)=>Date.parse(a.startAt)-Date.parse(b.startAt));
  return json({ok:true,checkedAt:new Date().toISOString(),services,maintenances:upcoming,incidents:(await getIncidents(env)).slice(0,20)},200,headers);
 }
 if(url.pathname.startsWith("/admin/")){
  const token=(request.headers.get("Authorization")||"").replace(/^Bearer\s+/i,"");
  if(!env.STATUS_ADMIN_TOKEN||token!==env.STATUS_ADMIN_TOKEN)return json({ok:false,error:"Non autorisé"},401,headers);
  if(!env.STATUS_KV)return json({ok:false,error:"Binding STATUS_KV manquant"},500,headers);
  if(url.pathname==="/admin/override"&&request.method==="POST"){
   const body=await request.json().catch(()=>null);
   if(!body||!SERVICES.some(s=>s.id===body.service)||!["operational","maintenance","outage","degraded"].includes(body.status))return json({ok:false,error:"Paramètres invalides"},400,headers);
   const overrides=await getOverrides(env);
   if(body.status==="operational"&&!body.message)delete overrides[body.service];
   else overrides[body.service]={status:body.status,message:String(body.message||"").slice(0,240),updatedAt:new Date().toISOString()};
   await env.STATUS_KV.put("overrides",JSON.stringify(overrides));
   const incidents=await getIncidents(env);
   incidents.unshift({title:SERVICES.find(s=>s.id===body.service).name,message:String(body.message||"Statut mis à jour").slice(0,240),status:body.status,createdAt:new Date().toISOString()});
   await env.STATUS_KV.put("incidents",JSON.stringify(incidents.slice(0,50)));
   return json({ok:true},200,headers);
  }
  if(url.pathname==="/admin/maintenance"&&request.method==="POST"){
   const body=await request.json().catch(()=>null);
   const scopes=["all",...SERVICES.map(s=>s.id)];
   const start=Date.parse(body?.startAt),end=Date.parse(body?.endAt);
   if(!body||!scopes.includes(body.scope)||!body.title||!Number.isFinite(start)||!Number.isFinite(end)||end<=start||end-start>30*24*60*60*1000)return json({ok:false,error:"Paramètres invalides. Vérifie le service, le titre, les dates et une durée maximale de 30 jours."},400,headers);
   const list=await getMaintenances(env);
   const item={id:crypto.randomUUID(),scope:body.scope,title:String(body.title).slice(0,120),message:String(body.message||"Maintenance planifiée").slice(0,500),startAt:new Date(start).toISOString(),endAt:new Date(end).toISOString(),createdAt:new Date().toISOString()};
   list.push(item);
   await env.STATUS_KV.put("maintenance_schedule",JSON.stringify(list));
   const incidents=await getIncidents(env);
   incidents.unshift({title:item.title,message:item.message+" · Du "+new Date(start).toLocaleString("fr-FR")+" au "+new Date(end).toLocaleString("fr-FR"),status:"maintenance",createdAt:new Date().toISOString()});
   await env.STATUS_KV.put("incidents",JSON.stringify(incidents.slice(0,50)));
   return json({ok:true,maintenance:item},200,headers);
  }
  if(url.pathname==="/admin/maintenance"&&request.method==="GET")return json({ok:true,maintenances:await getMaintenances(env)},200,headers);
  if(url.pathname==="/admin/maintenance"&&request.method==="DELETE"){
   const body=await request.json().catch(()=>({}));
   const list=await getMaintenances(env);
   const next=body?.id?list.filter(m=>m.id!==body.id):[];
   await env.STATUS_KV.put("maintenance_schedule",JSON.stringify(next));
   return json({ok:true,maintenances:next},200,headers);
  }
  if(url.pathname==="/admin/incident"&&request.method==="POST"){
   const body=await request.json().catch(()=>null);
   if(!body||!body.title||!body.message||!["operational","maintenance","outage","degraded"].includes(body.status))return json({ok:false,error:"Paramètres invalides"},400,headers);
   const incidents=await getIncidents(env);
   incidents.unshift({title:String(body.title).slice(0,120),message:String(body.message).slice(0,500),status:body.status,createdAt:new Date().toISOString()});
   await env.STATUS_KV.put("incidents",JSON.stringify(incidents.slice(0,50)));
   return json({ok:true},200,headers);
  }
  if(url.pathname==="/admin/incident"&&request.method==="DELETE"){await env.STATUS_KV.put("incidents","[]");return json({ok:true},200,headers);}
 }
 return json({ok:false,error:"Route introuvable"},404,headers);
}
export default {
 async fetch(request,env){try{return await handle(request,env);}catch(e){return json({ok:false,error:"Erreur interne"},500,cors(request));}},
 async scheduled(controller,env,ctx){ctx.waitUntil(monitor(env));}
};
