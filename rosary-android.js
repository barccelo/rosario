/* Preferencias propias de la APK. La web en Chrome no muestra estas opciones. */
(() => {
  'use strict';
  if (!window.RosarioAndroid) return;
  const key='rosario.android.preferences.v1';
  const validActions=['next','previous','system'];
  const isoDays=['L','M','X','J','V','S','D'];
  const defaults={up:'previous',down:'next',remind:true,time:'15:00',days:[1,2,3,4,5,6,7]};
  let saved={};
  try { saved=JSON.parse(localStorage.getItem(key)||'{}'); } catch {}
  const pref={...defaults,...saved};
  if(!validActions.includes(pref.up))pref.up=defaults.up;
  if(!validActions.includes(pref.down))pref.down=defaults.down;
  // Android guarda los recordatorios por separado del estado visual.
  // La preferencia nativa es la autoridad; así, una actualización no
  // confunde el 'false' antiguo del JS con una desactivación voluntaria.
  try{
    const [enabled,time,weekdays]=String(
      window.RosarioAndroid.getReminderSettings()).split('|');
    const days=weekdays?.split(',').map(Number);
    if((enabled==='1'||enabled==='0')&&
       /^([01]\d|2[0-3]):[0-5]\d$/.test(time)&&
       Array.isArray(days)&&days.length>0&&
       days.every(n=>Number.isInteger(n)&&n>=1&&n<=7)){
      pref.remind=enabled==='1';
      pref.time=time;
      pref.days=[...new Set(days)];
    }
  }catch{/* APK anterior: usar los valores disponibles en la web. */}
  if(!Array.isArray(pref.days)||!pref.days.length)pref.days=defaults.days.slice();

  function persist(){
    try {localStorage.setItem(key,JSON.stringify(pref));}catch{}
  }
  window.rosarioAndroidGetVolumeActions=()=>({up:pref.up,down:pref.down});
  function syncKeys(){
    window.RosarioAndroid.configureVolumeActions(pref.up,pref.down);
  }
  syncKeys();

  // La APK detecta los golpes con sus propios sensores. Android/Good
  // Lock no envían sus gestos al navegador y Rosario no puede cambiar
  // la acción global configurada en RegiStar.
  let backTapAvailable=false,backTapEnabled=false,backTapSensitivity=5;
  try{
    const [active,level,available]=String(
      window.RosarioAndroid.getBackTapSettings()).split('|');
    backTapAvailable=available==='1';
    backTapEnabled=active==='1'&&backTapAvailable;
    backTapSensitivity=Math.min(10,Math.max(1,parseInt(level,10)||5));
  }catch{}
  window.rosarioBackTapAdvance=()=>{
    if(document.hidden||document.getElementById('modal')?.open)return false;
    const pouch=document.querySelector('.rosario-pouch-layer');
    if(pouch&&!pouch.hidden)return false;
    if(typeof advance!=='function')return false;
    if(state.index<steps.length){
      advance();
      return true;
    }
    window.rosarioPouchFinish?.();
    return true;
  };

  const exactAllowed=()=>{
    try{return Boolean(window.RosarioAndroid.canScheduleExactReminder());}
    catch{return false;}
  };
  window.rosarioAndroidReminderPermission=allowed=>{
    const message=document.getElementById('androidReminderStatus');
    if(message && !allowed && pref.remind) {
      message.textContent='Permite las notificaciones de Rosario desde los ajustes de Android.';
    }
  };

  function fieldTitle(name){
    const label=document.createElement('label');
    label.className='android-setting-label';
    label.textContent=name;
    return label;
  }
  function createRow(name,setting){
    const row=document.createElement('label');
    row.className='android-setting-row';
    const title=document.createElement('span');
    title.textContent=name;
    const select=document.createElement('select');
    const choices=[
      ['next','Siguiente oración'],
      ['previous','Oración anterior'],
      ['system','Volumen del teléfono']
    ];
    choices.forEach(([value,text])=>{
      const option=document.createElement('option');
      option.value=value;option.textContent=text;
      select.append(option);
    });
    select.value=pref[setting];
    select.setAttribute('aria-label',name);
    select.addEventListener('change',()=>{
      pref[setting]=select.value;
      persist();syncKeys();
    });
    row.append(title,select);
    return row;
  }
  window.rosarioAndroidNavigationKeys=host=>{
    const keys=document.createElement('fieldset');
    keys.className='rosario-navigation-volume';
    const title=document.createElement('legend');
    title.textContent='Botones de volumen';
    keys.append(title,
      createRow('Botón de subir volumen','up'),
      createRow('Botón de bajar volumen','down'));
    host.append(keys);
  };
  function attachPreferences(){
    const host=document.getElementById('modalContent');
    if(!host || host.querySelector('.android-native-settings'))return;
    const root=document.createElement('section');
    root.className='android-native-settings';

    const gesture=document.createElement('fieldset');
    gesture.className='android-back-tap-setting';
    const gestureTitle=document.createElement('legend');
    gestureTitle.textContent='Doble toque trasero';
    const gestureRow=document.createElement('label');
    gestureRow.className='android-setting-row';
    const gestureLabel=document.createElement('span');
    gestureLabel.textContent='Avanzar a la siguiente oración';
    const gestureEnabled=document.createElement('input');
    gestureEnabled.type='checkbox';
    gestureEnabled.checked=backTapEnabled;
    gestureEnabled.disabled=!backTapAvailable;
    gestureEnabled.setAttribute('aria-label','Doble toque trasero para avanzar');
    gestureRow.append(gestureLabel,gestureEnabled);

    // Deslizador nativo de 10 niveles, conectado directamente al
    // umbral de aceleración del detector de la APK.
    const sensitivityRow=document.createElement('div');
    sensitivityRow.className='android-back-tap-sensitivity';
    const sensitivityHeader=document.createElement('div');
    sensitivityHeader.className='android-back-tap-sensitivity-header';
    const sensitivityLabel=document.createElement('label');
    sensitivityLabel.textContent='Sensibilidad';
    const sensitivityValue=document.createElement('output');
    sensitivityValue.className='android-back-tap-sensitivity-value';
    const sensitivity=document.createElement('input');
    sensitivity.type='range';
    sensitivity.min='1';
    sensitivity.max='10';
    sensitivity.step='1';
    sensitivity.value=String(backTapSensitivity);
    sensitivity.id='androidBackTapSensitivity';
    sensitivityLabel.htmlFor=sensitivity.id;
    sensitivity.setAttribute('aria-label','Sensibilidad del doble toque trasero');
    sensitivity.disabled=!backTapAvailable||!backTapEnabled;
    sensitivityHeader.append(sensitivityLabel,sensitivityValue);
    const limits=document.createElement('div');
    limits.className='android-back-tap-limits';
    const left=document.createElement('span');
    left.textContent='Menor';
    const right=document.createElement('span');
    right.textContent='Mayor';
    limits.append(left,right);
    // El control táctil permanece accesible, pero su apariencia nativa
    // se oculta: algunos WebView agrandan la pista a más de 50 px.
    // Una pista propia de 4 px mantiene siempre la línea de Rosario.
    const slider=document.createElement('div');
    slider.className='android-back-tap-slider';
    const rail=document.createElement('div');
    rail.className='android-back-tap-rail';
    const thumb=document.createElement('span');
    thumb.className='android-back-tap-thumb';
    thumb.setAttribute('aria-hidden','true');
    slider.append(rail,thumb,sensitivity);
    sensitivityRow.append(sensitivityHeader,slider,limits);
    const syncSensitivityUI=()=>{
      const level=Math.min(10,Math.max(1,Number(sensitivity.value)||5));
      sensitivityValue.textContent=level+' / 10';
      sensitivity.setAttribute('aria-valuetext','Nivel '+level+' de 10');
      slider.style.setProperty('--backtap-progress',((level-1)/9*100)+'%');
      slider.style.setProperty('--backtap-progress-fraction',String((level-1)/9));
      sensitivity.disabled=!backTapEnabled||!backTapAvailable;
      sensitivityRow.classList.toggle('is-disabled',sensitivity.disabled);
    };
    const updateGesture=()=>{
      backTapEnabled=gestureEnabled.checked;
      backTapSensitivity=Math.min(10,Math.max(1,Number(sensitivity.value)||5));
      syncSensitivityUI();
      try{
        window.RosarioAndroid.configureBackTap(
          backTapEnabled,backTapSensitivity);
      }catch{}
    };
    gestureEnabled.addEventListener('change',updateGesture);
    sensitivity.addEventListener('input',updateGesture);
    syncSensitivityUI();
    gesture.append(gestureTitle,gestureRow,sensitivityRow);
    root.append(gesture);

    const reminder=document.createElement('fieldset');
    reminder.className='android-reminder';
    reminder.setAttribute('aria-label','Recordatorio para rezar');
    const toggle=document.createElement('label');
    toggle.className='android-setting-row';
    const txt=document.createElement('span');
    txt.textContent='Activar recordatorio';
    const enabled=document.createElement('input');
    enabled.type='checkbox';enabled.checked=Boolean(pref.remind);
    enabled.setAttribute('aria-label','Activar recordatorio');
    toggle.append(txt,enabled);
    reminder.append(toggle);

    const timeLabel=fieldTitle('Hora del aviso');
    const time=document.createElement('input');
    time.type='time';
    time.value=/^([01]\d|2[0-3]):[0-5]\d$/.test(pref.time)?pref.time:'15:00';
    timeLabel.append(time);
    reminder.append(timeLabel);

    const daysTitle=document.createElement('p');
    daysTitle.className='android-setting-days-title';
    daysTitle.textContent='Días de la semana';
    const days=document.createElement('div');
    days.className='android-setting-days';
    isoDays.forEach((day,i)=>{
      const label=document.createElement('label');
      const input=document.createElement('input');
      input.type='checkbox';input.value=String(i+1);
      input.checked=pref.days.includes(i+1);
      const name=document.createElement('span');name.textContent=day;
      label.append(input,name);
      days.append(label);
    });
    reminder.append(daysTitle,days);

    const exactStatus=document.createElement('p');
    exactStatus.id='androidExactReminderStatus';
    exactStatus.className='android-exact-reminder-status';
    exactStatus.setAttribute('role','status');
    const grantExact=document.createElement('button');
    grantExact.type='button';
    grantExact.className='android-grant-exact-reminder';
    grantExact.id='androidGrantExactReminder';
    grantExact.textContent='Autorizar alarmas puntuales';
    grantExact.onclick=()=>window.RosarioAndroid.requestExactReminderPermission();
    const refreshExactStatus=allowed=>{
      if(!enabled.checked){
        exactStatus.textContent='El recordatorio está desactivado.';
      }else if(allowed){
        exactStatus.textContent='Alarmas puntuales autorizadas. Las restricciones del teléfono aún pueden afectar el aviso.';
      }else{
        exactStatus.textContent='Android no ha autorizado las alarmas exactas. Los avisos pueden llegar unos minutos después.';
      }
      grantExact.hidden=!enabled.checked||allowed;
    };
    window.rosarioAndroidReminderExactPermission=refreshExactStatus;
    enabled.addEventListener('change',()=>refreshExactStatus(exactAllowed()));
    reminder.append(exactStatus,grantExact);

    const button=document.createElement('button');
    button.type='button';button.className='android-save-reminder';
    button.textContent='Guardar recordatorio';
    const status=document.createElement('p');
    status.id='androidReminderStatus';status.setAttribute('role','status');
    button.addEventListener('click',()=>{
      const selected=[...days.querySelectorAll('input:checked')]
        .map(el=>Number(el.value));
      if(enabled.checked&&!selected.length){
        status.textContent='Selecciona al menos un día.';return;
      }
      const [hour,minute]=(time.value||'15:00').split(':').map(Number);
      if(!Number.isInteger(hour)||!Number.isInteger(minute)){
        status.textContent='Selecciona una hora válida.';return;
      }
      pref.remind=enabled.checked;pref.time=time.value;
      pref.days=selected.length?selected:defaults.days.slice();
      persist();
      window.RosarioAndroid.configureReminder(
        pref.remind,hour,minute,pref.days.join(','));
      status.textContent=pref.remind?
        'Recordatorio guardado. Si Android solicita acceso a alarmas, autorízalo para mayor puntualidad.':
        'Recordatorio desactivado.';
      refreshExactStatus(exactAllowed());
    });
    reminder.append(button,status);
    root.append(reminder);

    // La comprobación manual permanece accesible aun cuando la app ya
    // esté actualizada, GitHub limite sus consultas o se haya cerrado
    // el aviso automático. No depende de una nueva apertura.
    const updates=document.createElement('fieldset');
    updates.className='android-update-check';
    const updatesTitle=document.createElement('legend');
    updatesTitle.textContent='Actualizaciones';
    const version=document.createElement('p');
    version.className='android-update-version';
    let installed='desconocida';
    try{installed=window.RosarioAndroid.getAppVersion()||installed;}catch{}
    version.textContent='Versión instalada: '+installed;
    const check=document.createElement('button');
    check.type='button';
    check.className='android-save-reminder';
    check.textContent='Comprobar actualizaciones';
    check.addEventListener('click',()=>{
      if(typeof window.rosarioCheckUpdates==='function')
        window.rosarioCheckUpdates();
    });
    const releases=document.createElement('a');
    releases.href='https://github.com/barccelo/rosario/releases/latest';
    releases.target='_blank';
    releases.rel='noopener noreferrer';
    releases.textContent='Ver APK en GitHub';
    updates.append(updatesTitle,version,check,releases);
    root.append(updates);
    host.append(root);
    refreshExactStatus(exactAllowed());
  }
  document.addEventListener('DOMContentLoaded',()=>{
    // Esperar a que los otros módulos terminen de envolver Ajustes.
    const settings=document.getElementById('settings');
    if(!settings)return;
    const existing=settings.onclick;
    settings.onclick=()=>{existing?.();attachPreferences();};
  });
})();
