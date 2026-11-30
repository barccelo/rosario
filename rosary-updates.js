/* Aviso ligero de actualizaciones: una consulta al abrir, nunca sondeo continuo.
   GitHub Releases sigue siendo la fuente de APK firmadas, sin servidor adicional. */
(() => {
  'use strict';
  const API='https://api.github.com/repos/barccelo/rosario/releases/latest';
  const RELEASES='https://github.com/barccelo/rosario/releases/latest';
  const isNative=typeof window.RosarioAndroid?.getAppVersion==='function';
  const isAndroid=/Android/i.test(navigator.userAgent);
  if(!isNative&&!isAndroid)return;

  const compare=(a,b)=>{
    const parse=v=>{
      const match=/^v?(\d+)\.(\d+)\.(\d+)$/.exec(String(v||''));
      return match?match.slice(1).map(Number):null;
    };
    const aa=parse(a),bb=parse(b);
    if(!aa||!bb)return 0;
    for(let i=0;i<3;i++)if(aa[i]!==bb[i])return aa[i]>bb[i]?1:-1;
    return 0;
  };
  const releaseAsset=(release)=>{
    const tag=String(release?.tag_name||'');
    if(!/^v\d+\.\d+\.\d+$/.test(tag)||release.draft||release.prerelease)return null;
    const name='Rosario-'+tag+'.apk';
    const url='https://github.com/barccelo/rosario/releases/download/'+tag+'/'+name;
    if(!release.assets?.some(a=>a.name===name&&a.state==='uploaded'&&a.browser_download_url===url))
      return null;
    return {tag,url};
  };
  const createNotice=(title,detail)=>{
    document.getElementById('rosaryUpdateNotice')?.remove();
    const root=document.createElement('section');
    root.id='rosaryUpdateNotice';
    root.className='rosary-update-notice';
    root.setAttribute('role','status');
    const heading=document.createElement('strong');
    heading.textContent=title;
    const description=document.createElement('p');
    description.textContent=detail;
    const actions=document.createElement('div');
    actions.className='rosary-update-actions';
    const later=document.createElement('button');
    later.type='button';
    later.className='rosary-update-later';
    later.textContent='Más tarde';
    later.onclick=()=>root.remove();
    actions.append(later);
    root.append(heading,description,actions);
    document.body.append(root);
    return {root,description,actions,later};
  };
  const addButton=(actions,text,fn)=>{
    const button=document.createElement('button');
    button.type='button';
    button.className='rosary-update-primary';
    button.textContent=text;
    button.addEventListener('click',fn);
    actions.append(button);
    return button;
  };
  const nativeDownload=(asset)=>{
    // Dos fuentes independientes (WebView y Android nativo) pueden
    // confirmar el mismo Release: no duplicar ni reiniciar el aviso.
    if(document.getElementById('rosaryUpdateNotice')?.dataset.releaseTag===asset.tag)
      return;
    const notice=createNotice('Rosario '+asset.tag+' disponible',
      'Hay una nueva versión. Descárgala y decide cuándo instalarla.');
    notice.root.dataset.releaseTag=asset.tag;
    const button=addButton(notice.actions,'Descargar APK',()=>{
      try{
        if(!window.RosarioAndroid.downloadUpdate(asset.url,asset.tag))
          throw new Error('No se pudo iniciar la descarga.');
        button.disabled=true;
        button.textContent='Descargando…';
        notice.description.textContent='Android descargará el APK firmado. No se instalará sin tu confirmación.';
        monitorDownload(notice,asset);
      }catch{
        notice.description.textContent='No se pudo iniciar la descarga desde Android.';
        button.disabled=false;
      }
    });
    const monitorDownload=(notice,asset)=>{
      const check=()=>{
        if(!notice.root.isConnected)return;
        let status=0;
        try{status=Number(window.RosarioAndroid.getUpdateDownloadStatus());}catch{}
        if(status===8){
          button.disabled=true;
          button.textContent='Descargado';
          notice.description.textContent='La descarga terminó. Android te pedirá confirmar la instalación.';
          addButton(notice.actions,'Instalar',()=>{
            try{
              window.RosarioAndroid.installDownloadedUpdate();
              notice.description.textContent='Confirma la instalación en Android. Si pide permiso para instalar desde Rosario, concédelo y vuelve a pulsar Instalar.';
            }catch{
              notice.description.textContent='No se pudo abrir el instalador de Android.';
            }
          });
          return;
        }
        if(status===16){
          button.disabled=false;
          button.textContent='Reintentar descarga';
          notice.description.textContent='Falló la descarga. Comprueba la conexión e inténtalo de nuevo.';
          return;
        }
        if(status===1||status===2||status===4||status===0){
          window.setTimeout(check,1400); // Sólo mientras se descarga, no consulta versiones.
        }
      };
      check();
    };
    try{
      if(window.RosarioAndroid.getDownloadedUpdateVersion()===asset.tag &&
         Number(window.RosarioAndroid.getUpdateDownloadStatus())===8){
        button.disabled=true;
        button.textContent='Descargado';
        addButton(notice.actions,'Instalar',()=>window.RosarioAndroid.installDownloadedUpdate());
        notice.description.textContent='El APK ya está descargado. Puedes instalarlo cuando quieras.';
      }
    }catch{}
  };

  const addReleaseLink=(actions,caption,url=RELEASES)=>{
    const link=document.createElement('a');
    link.className='rosary-update-primary';
    link.textContent=caption;
    link.href=url;
    link.rel='noopener noreferrer';
    link.target='_blank';
    actions.append(link);
    return link;
  };

  // La APK está disponible también si GitHub limita la API o falla la
  // conexión: no esconder la oferta durante 30 días por «Más tarde».
  // El enlace a Releases existe desde que abre la web Android; cuando
  // llega la consulta, se sustituye por la APK exacta y firmada.
  let webDownloadLink=null;
  const webOffer=()=>{
    if(!isAndroid||isNative||webDownloadLink?.isConnected)return;
    const notice=createNotice('Rosario también está disponible como aplicación',
      'Puedes instalar la APK para tener vibración nativa y usar el Rosario sin depender del navegador.');
    webDownloadLink=addReleaseLink(notice.actions,'Ver APK en GitHub');
  };

  let lastCheckAt=0;
  const checkUpdates=async({manual=false}={})=>{
    if(!isNative&&!isAndroid)return;
    lastCheckAt=Date.now();
    const progress=manual?createNotice('Comprobando actualizaciones…',
      'Consultando la última APK publicada en GitHub.'):null;
    const controller=new AbortController();
    const timeout=setTimeout(()=>controller.abort(),9000);
    try{
      const response=await fetch(API,{
        cache:'no-store',
        headers:{Accept:'application/vnd.github+json'},
        signal:controller.signal
      });
      if(!response.ok)throw new Error('HTTP '+response.status);
      const asset=releaseAsset(await response.json());
      if(!asset)throw new Error('Sin APK publicada en la versión consultada.');
      if(isNative){
        const installed=String(window.RosarioAndroid.getAppVersion()||'v0.0.0');
        if(compare(asset.tag,installed)>0){
          progress?.root.remove();
          nativeDownload(asset);
        }else if(progress){
          progress.root.querySelector('strong').textContent='Rosario actualizado';
          progress.description.textContent='Versión instalada: '+installed+
            '. Última publicada: '+asset.tag+'.';
          addReleaseLink(progress.actions,'Ver versiones');
        }
      }else if(isAndroid){
        // La oferta se muestra ANTES del fetch; la API solo mejora su enlace.
        if(webDownloadLink?.isConnected){
          webDownloadLink.href=asset.url;
          webDownloadLink.textContent='Descargar APK '+asset.tag;
        }
        if(progress){
          progress.root.querySelector('strong').textContent='APK disponible';
          progress.description.textContent='Versión '+asset.tag+
            ' publicada en GitHub.';
          addReleaseLink(progress.actions,'Descargar APK',asset.url);
        }
      }
    }catch(error){
      if(progress){
        progress.root.querySelector('strong').textContent='No se pudo comprobar';
        progress.description.textContent='GitHub no respondió. Puedes consultar la versión y descargar la APK desde su página de publicaciones.';
        addReleaseLink(progress.actions,'Ver versiones');
      }
      // Sin red, seguir rezando. La APK de Android conserva la opción
      // manual y la web muestra un enlace de descarga alternativo.
    }finally{
      clearTimeout(timeout);
    }
  };
  // Disparador automático independiente del evento de visibilidad:
  // MainActivity llama a éste al volver al primer plano.
  window.rosarioAutomaticUpdateCheck=()=>{
    if(Date.now()-lastCheckAt>=12000)checkUpdates();
  };
  // Android también consulta GitHub directamente para que el aviso no
  // dependa del resultado de fetch() dentro de WebView.
  window.rosarioNativeReleaseAvailable=(tag,url)=>{
    if(!isNative)return;
    const asset={tag:String(tag||''),url:String(url||'')};
    const expected='https://github.com/barccelo/rosario/releases/download/'+
      asset.tag+'/Rosario-'+asset.tag+'.apk';
    if(!/^v\d+\.\d+\.\d+$/.test(asset.tag)||asset.url!==expected)return;
    try{
      const installed=window.RosarioAndroid.getAppVersion();
      if(compare(asset.tag,installed)>0)nativeDownload(asset);
    }catch{}
  };
  window.rosarioCheckUpdates=()=>checkUpdates({manual:true});
  document.addEventListener('DOMContentLoaded',()=>{
    if(!isNative&&isAndroid)webOffer();
    checkUpdates();
    // Además de la llamada del sistema Android, cubrir WebView que
    // sí emite visibilitychange. Sólo limitar comprobaciones duplicadas.
    if(isNative)document.addEventListener('visibilitychange',()=>{
      if(!document.hidden)window.rosarioAutomaticUpdateCheck();
    });
  },{once:true});

})();
