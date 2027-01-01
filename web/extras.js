// Licence, rapport du jour et super administrateur de la version ordinateur.
// La protection réelle des données reste dans firestore.rules.
export function createExtras(ctx){
const{db,fs,esc,fc,dt,toast,draw}=ctx;
const{collection,doc,getDoc,getDocs,setDoc,query,where,serverTimestamp}=fs;
const ADMIN="massockjunior7@gmail.com",DAY=864e5;
const CONTACTS=["237693827462","237699703171","237683554844"];
const day=ms=>ms?new Date(ms).toLocaleDateString("fr-FR"):"inconnue";
const millis=v=>v?.toMillis?v.toMillis():0;
const sha=async t=>[...new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(t)))].map(b=>b.toString(16).padStart(2,"0")).join("");
const isAdmin=u=>!!u&&u.emailVerified&&String(u.email).toLowerCase()===ADMIN;

function licenseEnd(claims){let end=0;claims.map(c=>[millis(c.activatedAt),c.plan]).filter(c=>c[0]).sort((a,b)=>a[0]-b[0]).forEach(([at])=>end=Math.max(end,at)+30*DAY);return end}

async function check(u){
 setDoc(doc(db,"accounts",u.uid),{uid:u.uid,email:(u.email||"").slice(0,120),lastSeenAt:serverTimestamp()},{merge:true}).catch(()=>{});
 const news=await getDoc(doc(db,"announcements","current")).then(d=>d.data()?.message||"").catch(()=>"");
 if(isAdmin(u))return{ok:true,news};
 const cfg=await getDoc(doc(db,"app_config","current")).then(d=>d.data()||{}).catch(()=>({}));
 const contacts=["orange1","orange2","mtn"].map((k,i)=>cfg[k]??CONTACTS[i]).filter(Boolean);
 if(cfg.maintenance)return{ok:false,maintenance:true,message:cfg.maintenanceMessage,contacts,news};
 const control=await getDoc(doc(db,"account_controls",u.uid)).then(d=>d.data()||{}).catch(()=>({}));
 if(control.blocked)return{ok:false,blocked:true,contacts,news};
 const tr=doc(db,"license_trials",u.uid);
 let t=await getDoc(tr);
 if(!t.exists()){await setDoc(tr,{uid:u.uid,startedAt:serverTimestamp()});t=await getDoc(tr)}
 const claims=await getDocs(query(collection(db,"license_claims"),where("uid","==",u.uid)));
 const end=Math.max(licenseEnd(claims.docs.map(d=>d.data())),control.extraUntil||0,millis(t.data()?.startedAt)+(cfg.trialDays??7)*DAY);
 return{ok:end>Date.now(),end,contacts,news};
}

function lockScreen(el,u,state,retry){
 const stop=state.blocked||state.maintenance;
 el.innerHTML=`<h2>${state.maintenance?"Maintenance":state.blocked?"Compte suspendu":"Licence expirée"}</h2><p class="mu">${state.maintenance?esc(state.message||"Réessayez un peu plus tard."):state.blocked?"Contactez l'administrateur.":"Entrez un code d'activation pour continuer."}</p>${stop?"":`<input id="code" placeholder="SMART-BOUTIQUE-XXXX-XXXX-XXXX" style="width:100%;margin-bottom:8px"><button class="p" id="act">Activer</button>`}<p>${(state.contacts||CONTACTS).map(n=>`<a href="https://wa.me/${encodeURIComponent(n)}" target="_blank">WhatsApp +${esc(n)}</a>`).join("<br>")}</p><button id="again">Actualiser</button>`;
 el.querySelector("#again").onclick=retry;
 el.querySelector("#act")?.addEventListener("click",async()=>{
  const code=el.querySelector("#code").value.trim().toUpperCase(),m=code.match(/^SMART-(BOUTIQUE|ENTREPRISE)(-[A-Z0-9]{4}){3}$/);
  if(!m)return toast("Format de code invalide");
  try{await setDoc(doc(db,"license_claims",await sha(code)),{uid:u.uid,plan:m[1],activatedAt:serverTimestamp()});toast("Licence activée");retry()}
  catch(e){toast("Code invalide ou déjà utilisé")}});
}

// ---------- Rapport du jour ----------
let reportDay=new Date().toLocaleDateString("en-CA");
function report(m,P,S,store){
 const start=new Date(reportDay+"T00:00:00").getTime(),end=new Date(start).setDate(new Date(start).getDate()+1);
 const all=S.filter(s=>s.clientCreatedAt>=start&&s.clientCreatedAt<end),ok=all.filter(s=>s.status==="VALIDEE"),ko=all.filter(s=>s.status!=="VALIDEE");
 const sum=(a,f)=>a.reduce((t,x)=>t+(f(x)||0),0);
 const act=P.filter(p=>p.status==="ACTIF"),out=act.filter(p=>p.stockQuantity<=0),low=act.filter(p=>p.stockQuantity>0&&p.stockQuantity<=p.minThreshold);
 const pay={},sold={};
 ok.forEach(s=>{pay[s.paymentMethod]=(pay[s.paymentMethod]||0)+s.totalAmount;(s.items||[]).forEach(i=>{const x=sold[i.name]||(sold[i.name]={n:0,t:0});x.n+=i.qty;x.t+=i.qty*i.price})});
 const card=(n,title,color,head,rows,empty)=>`<section style="--k:${color}"><h3>${n}. ${title}</h3><table>${rows.length&&head?`<tr>${head.map(h=>`<th>${h}</th>`).join("")}</tr>`:""}${rows.map(r=>`<tr>${r.map(v=>`<td>${esc(v)}</td>`).join("")}</tr>`).join("")||`<tr><td>${empty}</td></tr>`}</table></section>`;
 m.innerHTML=`<div class="bar noprint"><input type="date" id="rd" value="${reportDay}"><button class="p" id="pr">Imprimer / PDF</button></div><div id="rap"><div class="rh"><b>${esc(store)}</b><span>RAPPORT JOURNALIER · ${day(start)}</span></div><div class="rg">
${card(1,"Tableau de bord","#0b7a2b",null,[["Chiffre d'affaires (TTC)",fc(sum(ok,s=>s.totalAmount))],["Bénéfice brut",fc(sum(ok,s=>s.profit))],["Nombre de ventes",ok.length],["Quantité vendue",sum(ok,s=>s.itemCount)],["Ventes annulées",ko.length+" ("+fc(sum(ko,s=>s.totalAmount))+")"]])}
${card(2,"Encaissements","#3e1284",null,Object.entries(pay).map(([k,v])=>[k,fc(v)]),"Aucun encaissement")}
${card(3,`Ruptures de stock (${out.length})`,"#d20f12",["Produit","Catégorie"],out.map(p=>[p.name,p.categoryName]),"Aucune rupture")}
${card(4,`Stock faible (${low.length})`,"#d95a0b",["Produit","Reste","Seuil"],low.map(p=>[p.name,p.stockQuantity,p.minThreshold]),"Aucun stock faible")}
${card(5,"Produits vendus","#0a1f5c",["Produit","Qté","Montant"],Object.entries(sold).sort((a,b)=>b[1].t-a[1].t).map(([k,v])=>[k,v.n,fc(v.t)]),"Aucun détail")}
${card(6,"Ventes du jour","#123a9c",["Facture","Client","Total"],ok.map(s=>[s.invoiceNumber,s.customerName||"Comptant",fc(s.totalAmount)]),"Aucune vente")}
</div><p class="mu">Crédits clients, dépenses et caisse : disponibles dans le rapport du téléphone, ces données ne sont pas synchronisées.</p><div class="sg"><span>Signature du responsable</span><span>Validation du patron</span></div></div>`;
 m.querySelector("#rd").onchange=e=>{if(e.target.value){reportDay=e.target.value;draw()}};
 m.querySelector("#pr").onclick=()=>window.print();
}

// ---------- Super administrateur ----------
let accounts=null,lastCode="",search="";
async function load(){
 const all=async n=>(await getDocs(collection(db,n))).docs.map(d=>({id:d.id,...d.data()}));
 const[a,c,t,l]=await Promise.all([all("accounts"),all("account_controls"),all("license_trials"),all("license_claims")]);
 accounts=a.map(x=>{const k=c.find(y=>y.id===x.id)||{},trial=millis(t.find(y=>y.id===x.id)?.startedAt),end=Math.max(licenseEnd(l.filter(y=>y.uid===x.id)),k.extraUntil||0,trial?trial+7*DAY:0);
  return{...x,blocked:!!k.blocked,end,seen:millis(x.lastSeenAt)}}).sort((a,b)=>b.seen-a.seen);
}
function admin(m){
 if(!accounts){m.innerHTML='<p class="mu">Chargement…</p>';accounts=[];load().then(draw).catch(e=>{toast("Lecture refusée : publiez les règles Firestore")});return}
 const now=Date.now(),list=accounts.filter(a=>`${a.storeName||""} ${a.email} ${a.city||""}`.toLowerCase().includes(search.toLowerCase()));
 m.innerHTML=`<div class="g" style="margin-bottom:12px"><div class="c"><span class="mu">Comptes</span><b>${accounts.length}</b></div><div class="c"><span class="mu">Actifs</span><b class="ok">${accounts.filter(a=>!a.blocked&&a.end>now).length}</b></div><div class="c"><span class="mu">Bloqués</span><b class="ko">${accounts.filter(a=>a.blocked).length}</b></div></div>
<div class="bar"><button id="cb" class="p">Code BOUTIQUE</button><button id="ce" class="p">Code ENTREPRISE</button><button id="an">Annonce</button><button id="rl">Actualiser</button></div>${lastCode?`<p>Code à copier : <b>${lastCode}</b></p>`:""}
<div class="bar"><input id="as" placeholder="Rechercher un compte…" value="${esc(search)}"></div><div class="t"><table><tr><th>Boutique</th><th>E-mail</th><th>Ville</th><th>Téléphone</th><th>Activité</th><th>Licence</th><th></th></tr>${list.map(a=>`<tr><td>${esc(a.storeName||"—")}</td><td>${esc(a.email)}</td><td>${esc(a.city)}</td><td>${esc(a.phone)}</td><td>${dt(a.seen)}</td><td class="${!a.blocked&&a.end>now?"ok":"ko"}">${a.blocked?"Bloqué":a.end>now?"Jusqu'au "+day(a.end):"Expirée"}</td><td><button data-p="${a.id}">+30 j</button> <button data-b="${a.id}">${a.blocked?"Débloquer":"Bloquer"}</button></td></tr>`).join("")}</table></div>`;
 const run=async(f,ok)=>{try{await f();toast(ok);await load();draw()}catch(e){toast("Échec : "+(e.code||e.message))}};
 const i=m.querySelector("#as");i.oninput=()=>{search=i.value;const p=i.selectionStart;draw();const j=document.querySelector("#as");j.focus();j.setSelectionRange(p,p)};
 m.querySelector("#rl").onclick=()=>run(async()=>{},"Actualisé");
 const make=plan=>run(async()=>{const al="ABCDEFGHJKLMNPQRSTUVWXYZ23456789",r=crypto.getRandomValues(new Uint8Array(12)),s=[...r].map(x=>al[x%32]).join(""),code=`SMART-${plan}-${s.slice(0,4)}-${s.slice(4,8)}-${s.slice(8)}`;
  await setDoc(doc(db,"license_codes",await sha(code)),{plan,createdAt:serverTimestamp()});lastCode=code},"Code créé");
 m.querySelector("#cb").onclick=()=>make("BOUTIQUE");m.querySelector("#ce").onclick=()=>make("ENTREPRISE");
 m.querySelector("#an").onclick=()=>{const d=document.querySelector("#dlg");d.innerHTML=`<h3>Annonce à tous</h3><label>Message (vide = retirer)</label><input id="msg" maxlength="500"><div class="bar" style="margin-top:12px"><button class="p" id="send">Publier</button><button id="no">Annuler</button></div>`;d.showModal();
  d.querySelector("#no").onclick=()=>d.close();d.querySelector("#send").onclick=()=>{const message=d.querySelector("#msg").value.trim();d.close();run(()=>setDoc(doc(db,"announcements","current"),{message,id:Date.now()}),"Annonce mise à jour")}};
 const find=id=>accounts.find(a=>a.id===id),ctl=(id,data)=>setDoc(doc(db,"account_controls",id),data,{merge:true});
 m.querySelectorAll("[data-p]").forEach(b=>b.onclick=()=>{const a=find(b.dataset.p);if(confirm("Ajouter 30 jours à "+(a.storeName||a.email)+" ?"))run(()=>ctl(a.id,{extraUntil:Math.max(Date.now(),a.end)+30*DAY}),"Licence prolongée")});
 m.querySelectorAll("[data-b]").forEach(b=>b.onclick=()=>{const a=find(b.dataset.b);if(confirm((a.blocked?"Débloquer ":"Bloquer ")+(a.storeName||a.email)+" ?"))run(()=>ctl(a.id,{blocked:!a.blocked}),"Compte mis à jour")});
}
return{isAdmin,check,lockScreen,report,admin,reset(){accounts=null;lastCode="";search=""}};
}
