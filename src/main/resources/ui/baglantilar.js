'use strict';
const el = id => document.getElementById(id);
const form = el('kayit'), alan = form.elements;
let token = '';
const adlar = {
 sql_hedefleri:'Bağlantıları listele', sql_baglanti_kontrol:'Bağlantıyı sına', sql_tablolar:'Tabloları listele',
 sql_tablo_yapisi:'Tablo yapısını incele', sql_tablo_ddl:'Tablo DDL bilgilerini getir',
 sql_kontrol:'SQL denetle', sql_sorgula:'Veri sorgula'
};
function bildir(metin, hata=false) {
 el('durum').textContent=metin;
 el('durum').classList.toggle('red',hata);
}
async function api(yol, veri, method=veri?'POST':'GET') {
 const response=await fetch('/api/'+yol,{
  method, headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},
  body:JSON.stringify(veri),cache:'no-store',redirect:'error'
 });
 if(response.status===401){kilitle();throw Error('Token geçersiz. Dosyadaki güncel anahtarı girin.');}
 const sonuc=await response.json();
 if(!response.ok)throw Error(sonuc.mesaj||sonuc.kod||'İşlem başarısız.');
 return sonuc;
}
function kilitle(){
 token=''; el('panel').hidden=el('kilit').hidden=true;el('giris').hidden=false;
 el('liste').replaceChildren();el('aracListe').replaceChildren();el('token').value='';
 if(typeof inceleSifirla==='function')inceleSifirla();
 el('pencere').close();form.reset();bildir('');
}
function satir(baslik,alt){
 const row=document.createElement('div'),bilgi=document.createElement('div'),detay=document.createElement('span');
 row.className='satir';detay.className='alt';detay.textContent=alt;
 const b=document.createElement('strong');b.textContent=baslik;bilgi.append(b,detay);row.append(bilgi);return row;
}
function anahtar(ad,acik,is){
 const label=document.createElement('label'),input=document.createElement('input');
 input.type='checkbox';input.role='switch';input.checked=acik;input.setAttribute('aria-label',ad);
 label.append(acik?'Açık':'Kapalı',input);
 input.onchange=async()=>{
  input.disabled=true;
  try{await is(input.checked);await yenile();bildir(ad+' '+(input.checked?'açıldı.':'kapatıldı.'));}
  catch(e){input.checked=acik;bildir(e.message,true);}
  finally{input.disabled=false;}
 };
 return label;
}
async function yenile(){
 const [db,tools]=await Promise.all([api('baglantilar'),api('mcp-araclari')]);
 const liste=el('liste');liste.replaceChildren();
 if(!db.hedefler.length)liste.append(satir('Henüz bağlantı yok','İlk veritabanınızı Yeni bağlantı ile ekleyin.'));
 for(const h of db.hedefler){
  const tur=h.tur==='SYBASE'?'Sybase':'PostgreSQL';
  const row=satir(h.hedef,tur+' · '+h.sema+(db.varsayilanHedef===h.hedef?' · Varsayılan':''));
  const detay=document.createElement('span');detay.className='alt';
  const adres=h.ozelUrl?'Özel JDBC adresi':h.adres?h.adres+':'+h.port:'Sunucu girilmedi';
  detay.textContent=[adres,h.veritabani,h.kullanici].filter(Boolean).join(' · ');
  row.firstChild.append(detay);
  const duzenle=document.createElement('button');duzenle.textContent='Düzenle';
  duzenle.onclick=()=>formAc(h);row.append(duzenle);
  if(h.ayarlandi){
   const test=document.createElement('button');test.textContent='Sına';
   test.onclick=async()=>{
    test.disabled=true;bildir('Bağlantı sınanıyor…');
    try{await api('sql/baglanti-kontrol',{hedef:h.hedef});bildir(h.hedef+' bağlantısı başarılı.');}
    catch(e){bildir(e.message,true);}finally{test.disabled=false;}
   };
   row.append(test,'Veri sorgulama',anahtar(h.hedef+' veri sorgulama izni',h.sorguIzni,acik=>api('sql/sorgu-izni',{hedef:h.hedef,acik})));
  }else row.append('Bilgiler eksik');
  liste.append(row);
 }
 el('aracListe').replaceChildren();
 for(const a of tools){
  const row=satir(adlar[a.ad]||a.ad,a.ad+(a.acik&&!a.etkin?' · Bağlantıda veri sorgulama izni gerekiyor':''));
  row.append(anahtar(a.ad,a.acik,acik=>api('mcp-araclari',{ad:a.ad,acik})));
  el('aracListe').append(row);
 }
}
el('giris').onsubmit=async e=>{
 e.preventDefault();token=el('token').value.trim();el('token').value='';
 try{await yenile();el('panel').hidden=el('kilit').hidden=false;el('giris').hidden=true;bildir('');}
 catch(err){bildir(err.message,true);}
};
el('kilit').onclick=kilitle;
el('yenile').onclick=()=>yenile().then(()=>bildir('Liste güncellendi.')).catch(e=>bildir(e.message,true));
const sekmeler={vt:'baglantilar',mcp:'araclar',incele:'inceleme'};
for(const id of Object.keys(sekmeler)) el(id).onclick=()=>{
 for(const [tab,bolum] of Object.entries(sekmeler)){el(tab).setAttribute('aria-pressed',String(id===tab));el(bolum).hidden=id!==tab;}
 bildir('');
 if(id==='incele')hedefleriDoldur().catch(e=>bildir(e.message,true));
};
alan.tur.onchange=()=>{
 const sybase=alan.tur.value==='SYBASE';
 alan.port.value=sybase?5000:5432;alan.sema.value=sybase?'dbo':'public';
 el('driver').hidden=!sybase;alan.surucu.value='otomatik';
};
function formAc(h){
 form.reset();
 alan.ad.readOnly=Boolean(h);
 el('formBaslik').textContent=h?'Bağlantıyı düzenle':'Yeni bağlantı';
 form.querySelector('.ana').textContent=h?'Güncelle':'Kaydet';
 alan.parola.placeholder=h?.parolaVar?'********':'';
 if(h){
  alan.ad.value=h.hedef;
  for(const ad of ['tur','adres','port','veritabani','sema','kullanici','surucu'])alan[ad].value=h[ad];
  el('driver').hidden=h.tur!=='SYBASE';
 }else alan.tur.onchange();
 const notlar=[];
 if(h?.ozelUrl)notlar.push('Bu kayıtta özel JDBC adresi var. Kaydederseniz girilen sunucu ve port kullanılacak.');
 if(h?.parolaVar)notlar.push('Parolayı boş bırakırsanız mevcut parola korunur. Sunucu, sürücü veya kullanıcı değişirse parolayı yeniden girin.');
 notlar.push(h?'Güncelleme sonrası veri sorgulama kapatılır.':'Veri sorgulama kapalı başlar.');
 el('ipucu').textContent=notlar.join(' ');
 el('hata').textContent='';el('pencere').showModal();
}
el('yeni').onclick=()=>formAc(null);
el('iptal').onclick=()=>el('pencere').close();
el('pencere').onclose=()=>form.reset();
form.onsubmit=async e=>{
 e.preventDefault();
 const bilgi=Object.fromEntries(new FormData(form));bilgi.port=Number(bilgi.port);
 const btn=form.querySelector('.ana');btn.disabled=true;
 const duzenleme=alan.ad.readOnly;
 try{
  await api('baglantilar',bilgi,duzenleme?'PUT':'POST');
  el('pencere').close();await yenile();
  bildir(duzenleme?'Bağlantı güncellendi. Veri sorgulama kapalı.':'Bağlantı kaydedildi. Veri sorgulama kapalı.');
 }
 catch(err){(el('pencere').open?el('hata'):el('durum')).textContent=err.message;}
 finally{btn.disabled=false;}
};

// ---- İncele ve aktar ----
const secili=new Set();
let hedefler=[], acikTablo='';
const yerel={
 al:(k,v='')=>{try{return localStorage.getItem('psql.'+k)??v;}catch{return v;}},
 koy:(k,v)=>{try{v?localStorage.setItem('psql.'+k,v):localStorage.removeItem('psql.'+k);}catch{}}
};
const notAnahtari=()=>'iliski.'+el('iHedef').value+'.'+el('iSema').value.trim();
function yeni(tag,metin,sinif){const e=document.createElement(tag);if(metin!=null)e.textContent=metin;if(sinif)e.className=sinif;return e;}
function inceleSifirla(){
 secili.clear();hedefler=[];acikTablo='';
 el('iHedef').replaceChildren();el('tabloListe').replaceChildren(yeni('li','Bağlantı ve şema seçip tabloları getirin.','alt'));
 el('yapi').replaceChildren(yeni('p','Kolonlarını görmek için listeden bir tablo adına tıklayın.','alt bos'));
 el('sonuc').textContent='';sayacGuncelle();
}
async function hedefleriDoldur(){
 const db=await api('baglantilar');
 hedefler=db.hedefler.filter(h=>h.ayarlandi);
 const sec=el('iHedef'),onceki=sec.value||yerel.al('hedef')||db.varsayilanHedef;
 sec.replaceChildren(...hedefler.map(h=>{const o=yeni('option',h.hedef+' ('+(h.tur==='SYBASE'?'Sybase':'PostgreSQL')+')');o.value=h.hedef;return o;}));
 if(!hedefler.length){bildir('Önce Veritabanları sekmesinden eksiksiz bir bağlantı ekleyin.',true);return;}
 sec.value=hedefler.some(h=>h.hedef===onceki)?onceki:hedefler[0].hedef;
 if(!el('iSema').value)hedefSecildi();
 if(!el('iKlasor').value)el('iKlasor').value=yerel.al('klasor');
}
function hedefSecildi(){
 const h=hedefler.find(x=>x.hedef===el('iHedef').value);
 el('iSema').value=h?.sema||'';notuYukle();
}
function notuYukle(){el('iIliski').value=yerel.al(notAnahtari());}
el('iHedef').onchange=()=>{hedefSecildi();inceleTemizle();};
el('iSema').onchange=()=>{notuYukle();inceleTemizle();};
el('iIliski').oninput=()=>yerel.koy(notAnahtari(),el('iIliski').value);
function inceleTemizle(){
 secili.clear();acikTablo='';sayacGuncelle();
 el('tabloListe').replaceChildren(yeni('li','Tabloları getirin.','alt'));
 el('yapi').replaceChildren(yeni('p','Kolonlarını görmek için listeden bir tablo adına tıklayın.','alt bos'));
}
function sayacGuncelle(){
 const n=secili.size;el('sayac').textContent=n?n+' tablo seçili':'';
 el('seciliKaydet').disabled=!n;el('seciliKaydet').textContent=n?'Seçilenleri kaydet ('+n+')':'Seçilenleri kaydet';
 const kutular=[...el('tabloListe').querySelectorAll('input[type=checkbox]')];
 el('tumu').checked=kutular.length>0&&kutular.every(k=>k.checked);
}
el('secim').onsubmit=async e=>{
 e.preventDefault();
 const btn=e.submitter;btn.disabled=true;bildir('Tablolar getiriliyor…');
 const sema=el('iSema').value.trim();
 try{
  const r=await api('sql/tablolar',{hedef:el('iHedef').value,ara:el('iAra').value.trim()||null});
  const liste=r.tablolar.filter(t=>t.tablo.toLowerCase().startsWith(sema.toLowerCase()+'.'));
  secili.clear();acikTablo='';
  const ul=el('tabloListe');ul.replaceChildren();
  if(!liste.length)ul.append(yeni('li',"'"+sema+"' şemasında tablo bulunamadı.",'alt'));
  for(const t of liste){
   const ad=t.tablo.slice(sema.length+1),li=yeni('li');
   const kutu=document.createElement('input');kutu.type='checkbox';kutu.dataset.ad=ad;kutu.setAttribute('aria-label',ad+' seç');
   const gorunum=t.tur!=='tablo'&&t.tur!=='bolumlu tablo';
   kutu.disabled=gorunum;kutu.title=gorunum?'Görünümler aktarılmaz, yalnız incelenir':'';
   kutu.onchange=()=>{kutu.checked?secili.add(ad):secili.delete(ad);sayacGuncelle();};
   const b=yeni('button',ad,'link');b.type='button';b.onclick=()=>yapiGoster(t.tablo,b);
   const bilgi=[gorunum?'görünüm':null,t.tahminiSatir>=0?'~'+t.tahminiSatir.toLocaleString('tr-TR')+' satır':null].filter(Boolean).join(' · ');
   li.append(kutu,b);if(bilgi)li.append(yeni('span',bilgi,'alt'));
   if(t.aciklama)li.title=t.aciklama;
   ul.append(li);
  }
  sayacGuncelle();
  bildir(liste.length+' tablo listelendi.'+(r.uyari?' '+r.uyari:''));
 }catch(err){bildir(err.message,true);}
 finally{btn.disabled=false;}
};
el('tumu').onchange=()=>{
 // Deger once alinir: her kutunun onchange'i sayaci (ve "Tümü"yü) gunceller
 const hepsi=el('tumu').checked;
 for(const k of el('tabloListe').querySelectorAll('input[type=checkbox]:not(:disabled)')){
  k.checked=hepsi;hepsi?secili.add(k.dataset.ad):secili.delete(k.dataset.ad);
 }
 sayacGuncelle();
};
async function yapiGoster(tablo,btn){
 for(const b of el('tabloListe').querySelectorAll('button.secik'))b.classList.remove('secik');
 btn.classList.add('secik');acikTablo=tablo;
 const kutu=el('yapi');kutu.replaceChildren(yeni('p','Yükleniyor…','alt'));
 try{
  const r=await api('sql/tablo-yapisi',{hedef:el('iHedef').value,tablo});
  if(acikTablo!==tablo)return;
  kutu.replaceChildren(yeni('h2',r.tablo));
  if(r.aciklama)kutu.append(yeni('p',r.aciklama,'alt'));
  const tab=yeni('table'),bas=tab.createTHead().insertRow();
  for(const s of ['Kolon','Tip','Boş olabilir','Varsayılan','Açıklama'])bas.append(yeni('th',s));
  const govde=tab.createTBody();
  for(const k of r.kolonlar||[]){
   const tr=govde.insertRow();
   const ad=yeni('td',k.ad);if(k.hassas)ad.append(yeni('span',' hassas','etiket'));
   tr.append(ad,yeni('td',k.tip+(k.boyut?'('+k.boyut+')':'')),yeni('td',k.bosOlabilir===true?'Evet':k.bosOlabilir===false?'Hayır':'?'),
    yeni('td',k.varsayilan??''),yeni('td',k.aciklama??''));
  }
  kutu.append(yeni('p',(r.kolonlar||[]).length+' kolon','alt'),tab);
  const listeler=[['Birincil anahtar',r.birincilAnahtar],['Anahtarlar',r.anahtarlar],['Yabancı anahtarlar',r.yabanciAnahtarlar],['İndeksler',r.indeksler]];
  for(const [baslik,deger] of listeler){
   if(!deger||!deger.length)continue;
   kutu.append(yeni('h3',baslik));const ul=yeni('ul','', 'kod');
   for(const d of deger)ul.append(yeni('li',typeof d==='string'?d:JSON.stringify(d)));
   kutu.append(ul);
  }
  if(r.not)kutu.append(yeni('p',r.not,'alt'));
 }catch(err){if(acikTablo===tablo)kutu.replaceChildren(yeni('p',err.message,'alt hata'));}
}
async function kaydet(tumSema){
 const hedef=el('iHedef').value,sema=el('iSema').value.trim(),klasor=el('iKlasor').value.trim();
 if(!hedef||!sema){bildir('Bağlantı ve şema seçin.',true);return;}
 if(!klasor){el('iKlasor').reportValidity();return;}
 const tablolar=[...secili];
 if(!tumSema&&!tablolar.length)return;
 const dugmeler=[el('tumSema'),el('seciliKaydet')];dugmeler.forEach(b=>b.disabled=true);
 const sonuc=el('sonuc');sonuc.textContent='';
 try{
  yerel.koy('klasor',klasor);yerel.koy('hedef',hedef);
  bildir('Şema kataloğu ve ilişkiler yazılıyor…');
  const paket=await api('sql/sema-aktar',{hedef,sema,kaydet:true,klasor,iliski_notu:el('iIliski').value.trim()||null});
  let yazilan=0,atlanan=0;const hatalar=[];
  if(tumSema){
   bildir('Tüm tablolar yazılıyor…');
   const r=await api('sql/tablo-aktar',{hedef,sema,kaydet:true,full:true,paket:paket.paket,klasor});
   yazilan=r.tabloSayisi;atlanan=r.atlanan;if(r.hataSayisi)hatalar.push(r.hataSayisi+' tablo yazılamadı (ayrıntı: '+r.hatalar+')');
  }else{
   for(const [i,tablo] of tablolar.entries()){
    bildir('Yazılıyor '+(i+1)+'/'+tablolar.length+': '+tablo);
    try{await api('sql/tablo-aktar',{hedef,sema,tablo,kaydet:true,paket:paket.paket,klasor});yazilan++;}
    catch(err){hatalar.push(tablo+': '+err.message);}
   }
  }
  sonuc.replaceChildren(yeni('strong','Kaydedildi: '),yeni('code',paket.dizin),
   yeni('span',' · '+yazilan+' tablo'+(atlanan?', '+atlanan+' atlandı':'')+' · ilişkiler.md'+(el('iIliski').value.trim()?' (elle girilenlerle)':'')));
  if(hatalar.length){const ul=yeni('ul');hatalar.forEach(h=>ul.append(yeni('li',h)));sonuc.append(ul);}
  bildir(hatalar.length?'Kayıt tamamlandı, bazı tablolar yazılamadı.':'Kayıt tamamlandı.',hatalar.length>0);
 }catch(err){bildir(err.message,true);}
 finally{el('tumSema').disabled=false;sayacGuncelle();}
}
el('aktarim').onsubmit=e=>{e.preventDefault();kaydet(false);};
el('tumSema').onclick=()=>{
 if(confirm("'"+el('iSema').value.trim()+"' şemasındaki tüm tablolar kaydedilecek. Büyük şemalarda uzun sürebilir. Devam edilsin mi?"))kaydet(true);
};