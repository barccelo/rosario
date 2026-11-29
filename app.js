const $=id=>document.getElementById(id);
const groups={Gozosos:['La Encarnación','La Visitación de Nuestra Señora a su prima Santa Isabel','El Nacimiento del Hijo de Dios en Belén','La Purificación de Nuestra Señora','El Niño perdido y hallado en el Templo'],Dolorosos:['La oración en el huerto','La flagelación del Señor','La coronación de espinas','La Cruz a cuestas','Jesús muere en la Cruz'],Gloriosos:['La Resurrección del Señor','La Ascensión del Señor','La venida del Espíritu Santo','La Asunción de Nuestra Señora','La Coronación de María Santísima'],Luminosos:['El Bautismo del Señor','Las bodas de Caná','El anuncio del Reino de Dios','La Transfiguración del Señor','La institución de la Eucaristía']};
const prayers={'Señal de la cruz':'Por la señal de la Santa Cruz, de nuestros enemigos líbranos, Señor, Dios nuestro. En el nombre del Padre, y del Hijo, y del Espíritu Santo. Amén.','Padrenuestro':'Padre nuestro, que estás en el cielo, santificado sea tu nombre; venga a nosotros tu reino; hágase tu voluntad en la tierra como en el cielo.\n\nDanos hoy nuestro pan de cada día; perdona nuestras ofensas, como también nosotros perdonamos a los que nos ofenden; no nos dejes caer en la tentación, y líbranos del mal. Amén.','Avemaría':'Dios te salve, María, llena eres de gracia; el Señor es contigo. Bendita tú eres entre todas las mujeres, y bendito es el fruto de tu vientre, Jesús.\n\nSanta María, Madre de Dios, ruega por nosotros, pecadores, ahora y en la hora de nuestra muerte. Amén.','Gloria':'Gloria al Padre, y al Hijo, y al Espíritu Santo. Como era en el principio, ahora y siempre, por los siglos de los siglos. Amén.','Jaculatoria':'María, Madre de gracia, Madre de misericordia, en la vida y en la muerte ampáranos, gran Señora. Amén.','Salve':'Dios te salve, Reina y Madre, Madre de misericordia, vida, dulzura y esperanza nuestra; Dios te salve.\n\nA ti llamamos los desterrados hijos de Eva; a ti suspiramos, gimiendo y llorando en este valle de lágrimas.\n\nEa, pues, Señora, abogada nuestra, vuelve a nosotros esos tus ojos misericordiosos; y después de este destierro, muéstranos a Jesús, fruto bendito de tu vientre.\n\n¡Oh clemente, oh piadosa, oh dulce siempre Virgen María!'};
// La primera oración visible, incluso antes de que se carguen los
// módulos de la secuencia completa, es la Estación al Santísimo.
prayers['Estación al Santísimo Sacramento']='℣. Alabado sea el Santísimo Sacramento del Altar.\n℟. Sea por siempre bendito y alabado.';
prayers['Alabanzas al Santísimo']='Alabanzas y gracias sean dadas en todo momento, al Santísimo y Divinísimo Sacramento del Altar.\n\nY bendita sea por siempre, la Santa e Inmaculada Concepción, de la Bienaventurada, siempre Virgen María, Madre de Dios y Madre nuestra.';
const invocations=['Santa María','Santa Madre de Dios','Santa Virgen de las vírgenes','Madre de Cristo','Madre de la Iglesia','Madre de la Misericordia','Madre de la divina gracia','Madre de la Esperanza','Madre purísima','Madre castísima','Madre virginal','Madre sin corrupción','Madre inmaculada','Madre amable','Madre admirable','Madre del Buen Consejo','Madre del Creador','Madre del Salvador','Virgen prudentísima','Virgen digna de veneración','Virgen digna de alabanza','Virgen poderosa','Virgen clemente','Virgen fiel','Espejo de justicia','Trono de sabiduría','Causa de nuestra alegría','Vaso espiritual','Vaso digno de honor','Vaso insigne de devoción','Rosa mística','Torre de David','Torre de marfil','Casa de oro','Arca de la alianza','Puerta del cielo','Estrella de la mañana','Salud de los enfermos','Refugio de los pecadores','Consuelo de los migrantes','Consuelo de los afligidos','Auxilio de los cristianos','Reina de los Ángeles','Reina de los Patriarcas','Reina de los Profetas','Reina de los Apóstoles','Reina de los Mártires','Reina de los Confesores','Reina de las Vírgenes','Reina de todos los Santos','Reina concebida sin pecado original','Reina elevada al cielo','Reina del Santísimo Rosario','Reina de la familia','Reina de la paz'];
prayers['Letanías']='Señor, ten piedad.\nCristo, ten piedad.\nSeñor, ten piedad.\nCristo, óyenos.\nCristo, escúchanos.\n\nDios, Padre celestial, ten misericordia de nosotros.\nDios Hijo, Redentor del mundo, ten misericordia de nosotros.\nDios Espíritu Santo, ten misericordia de nosotros.\nTrinidad Santa, un solo Dios, ten misericordia de nosotros.\n\n'+invocations.map(s=>s+', ruega por nosotros.').join('\n\n')+'\n\nCordero de Dios, que quitas los pecados del mundo, perdónanos, Señor.\nCordero de Dios, que quitas los pecados del mundo, escúchanos, Señor.\nCordero de Dios, que quitas los pecados del mundo, ten misericordia de nosotros.\n\nBajo tu amparo nos acogemos, Santa Madre de Dios: no desprecies las súplicas que te dirigimos en nuestras necesidades, antes bien, líbranos siempre de todos los peligros, Virgen gloriosa y bendita.\n\nRuega por nosotros, Santa Madre de Dios.\nPara que seamos dignos de alcanzar las promesas de nuestro Señor Jesucristo.\n\nTe suplicamos, Señor, que derrames tu gracia en nuestras almas, para que los que, por el anuncio del Ángel, hemos conocido la Encarnación de tu Hijo Jesucristo, por su Pasión y Cruz, seamos llevados a la gloria de su resurrección. Por Jesucristo nuestro Señor. Amén.';
const simpleActions=document.createElement('div');simpleActions.className='simpleActions';simpleActions.innerHTML='<button class="advance" id="simpleNext">Completar oración →</button><div class="actions"><button id="simpleBack">↶ Anterior</button><button id="simpleReset">↻ Reiniciar</button></div>';document.querySelector('section').append(simpleActions);const extraStyle=document.createElement('style');extraStyle.textContent='.simpleActions{display:none;max-width:320px;margin:0 auto 24px}.simple .simpleActions{display:block}.simpleActions .advance{margin-top:0}';document.head.append(extraStyle);$('simpleNext').onclick=()=>advance();$('simpleBack').onclick=()=>{state.index=Math.max(0,state.index-1);render()};$('simpleReset').onclick=()=>reset();
window.rosarioHadSavedStateAtLoad=(()=>{try{return localStorage.getItem('rosario')!==null}catch{return false}})();let saved={};try{saved=JSON.parse(localStorage.getItem('rosario')||'{}')}catch{}const today=['Gloriosos','Gozosos','Dolorosos','Gloriosos','Luminosos','Dolorosos','Gozosos'][new Date().getDay()];let state={index:0,group:today,mode:'simple',haptics:true,dark:false,...saved};if(!groups[state.group])state.group=today;if(!['long','double','triple'].includes(state.mysteryHapticMode))state.mysteryHapticMode='long';
if(!['system','soft','medium','strong'].includes(state.hapticIntensity))
  state.hapticIntensity='system';
let steps=[];
function makeSteps(){
  steps=[{title:'Estación al Santísimo Sacramento',kind:'dialogue',m:-1,
    verse:'Alabado sea el Santísimo Sacramento del Altar.',
    response:'Sea por siempre bendito y alabado.'}];
  for(let m=0;m<5;m++){
    steps.push({title:'Padrenuestro',m,bead:m*11});
    for(let n=1;n<=10;n++)steps.push({title:'Avemaría',m,n,bead:m*11+n});
    steps.push({title:'Gloria',m},{title:'Jaculatoria',m});
  }
  steps.push({title:'Salve',m:5},{title:'Letanías',m:5});
  const oldIndex=Math.max(0,Math.min(Number(state.index)||0,steps.length));
  const oldStep=steps[oldIndex];
  steps=steps.flatMap(step=>step.title==='Jaculatoria'?[step,{title:'Alabanzas al Santísimo',m:step.m}]:[step]);
  // Preserve the actual prayer when upgrading the previous saved sequence.
  state.index=state.sequenceVersion===2
    ? Math.max(0,Math.min(Number(state.index)||0,steps.length))
    : oldStep?steps.indexOf(oldStep):steps.length;
  state.sequenceVersion=2;
}
makeSteps();
function persist(){try{localStorage.setItem('rosario',JSON.stringify(state))}catch{}}
function render(){const s=steps[state.index];document.body.classList.toggle('simple',state.mode==='simple');document.body.classList.toggle('dark',state.dark);$('simple').classList.toggle('selected',state.mode==='simple');$('guided').classList.toggle('selected',state.mode==='guided');$('simple').setAttribute('aria-pressed',state.mode==='simple');$('guided').setAttribute('aria-pressed',state.mode==='guided');$('group').textContent='Misterios '+state.group.toLowerCase();$('date').textContent=new Date().toLocaleDateString('es',{weekday:'long',day:'numeric',month:'long'});$('mysteryNo').textContent=!s?'Rosario completado':s.m<0?'Comenzamos':s.m>4?'Oraciones finales':`Misterio ${s.m+1} de 5`;$('mystery').textContent=!s?'Gracias por este momento':s.m<0?'En el nombre del Padre':s.m>4?'Con María, nuestra Madre':groups[state.group][s.m];$('counter').textContent=s?(s.title+(s.n?` · ${s.n} de 10`:'')):'Que la paz te acompañe.';$('prayerTitle').textContent=s?s.title:'Oración terminada';$('prayer').textContent=s?prayers[s.title]:'El Señor nos bendiga, nos guarde de todo mal y nos lleve a la vida eterna. Amén.';$('stage').textContent=s&&s.m>=0&&s.m<5?`Misterio ${s.m+1} · ${state.group}`:'Santo Rosario';const pct=Math.round(state.index/steps.length*100);$('bar').style.width=pct+'%';$('percent').textContent=pct+'%';$('progressLabel').textContent=`${state.index} de ${steps.length} oraciones`;$('next').disabled=!s;$('next').textContent=s?'Completar oración →':'Rosario completado ✓';$('back').disabled=state.index===0;$('theme').textContent=state.dark?'Modo claro':'Modo oscuro';
let markup='';for(let i=0;i<55;i++){const a=Math.PI/2+(i/55)*Math.PI*2,x=220+176*Math.cos(a),y=228+203*Math.sin(a);const announcement=i%11===0
      ?steps.findIndex(t=>t.kind==='mystery'&&t.m===i/11):-1,
      idx=announcement>=0?announcement:steps.findIndex(t=>t.bead===i),
      done=idx<state.index,
      current=s&&(s.bead===i||announcement>=0&&state.index===announcement),
      r=i%11===0?7:5.2;markup+=`<g class="bead" tabindex="0" role="button" aria-label="${i%11===0?'Padrenuestro':'Avemaría '+i%11}, misterio ${Math.floor(i/11)+1}${done?', completada':''}" data-step="${idx}"><circle cx="${x}" cy="${y}" r="17" fill="transparent"/>${current?`<circle cx="${x}" cy="${y}" r="13" fill="#c5a36a" opacity=".3" filter="url(#glow)"/>`:''}<circle cx="${x}" cy="${y}" r="${r}" fill="${done?'#a78c60':current?'#ead5ad':state.dark?'#3d483d':'#f6f4ef'}" stroke="${current?'#aa8752':'#c3b79d'}" stroke-width="${current?2:1.4}"/></g>`}$('beads').innerHTML=markup;persist()}
// Patrones compartidos entre la web y Android; la muestra usa el mismo patrón.
function rosarioVibrate(sequence, preview=false){
  if(!state.haptics&&!preview)return;
  // 1-255 es el rango nativo de VibrationEffect; con «Sistema»
  // se conserva el comportamiento anterior (intensidad del dispositivo).
  const amplitudes={soft:90,medium:170,strong:255};
  const strength=amplitudes[state.hapticIntensity];
  if(strength&&window.RosarioAndroid?.vibrateWithAmplitude){
    const pulses=typeof sequence==='number'?[sequence]:sequence;
    window.RosarioAndroid.vibrateWithAmplitude(pulses.join(','),strength);
    return;
  }
  if(typeof sequence==='number'){
    if(window.RosarioAndroid?.vibrate)window.RosarioAndroid.vibrate(sequence);
    else navigator.vibrate?.(sequence);
    return;
  }
  if(sequence.length===3&&window.RosarioAndroid?.vibratePattern){
    window.RosarioAndroid.vibratePattern(...sequence);
  }else if(window.RosarioAndroid?.vibrateSequence){
    window.RosarioAndroid.vibrateSequence(sequence.join(','));
  }else navigator.vibrate?.(sequence);
}
// Patrones editables, con el mismo formato temporal para la web y Android.
// Las alternativas guardadas no alteran la forma (1, 2 o 3 pulsos).
const rosarioHapticDefaults={
  normal:440,
  long:1000,
  double:[300,80,300],
  triple:[270,120,270,120,270]
};
if(!state.hapticPatternEdits||typeof state.hapticPatternEdits!=='object'||
   Array.isArray(state.hapticPatternEdits))state.hapticPatternEdits={};
function rosarioValidHapticParts(parts,length){
  return Array.isArray(parts)&&parts.length===length&&
    parts.every((n,i)=>Number.isInteger(n)&&n>=20&&n<=1100);
}
window.rosarioGetHapticPattern=key=>{
  const base=rosarioHapticDefaults[key];
  if(base===undefined)return null;
  const saved=state.hapticPatternEdits[key];
  const length=Array.isArray(base)?base.length:1;
  const pieces=Array.isArray(saved)?saved:[saved];
  const value=rosarioValidHapticParts(pieces,length)?saved:base;
  return Array.isArray(value)?[...value]:value;
};
window.rosarioSetHapticPattern=(key,values)=>{
  const base=rosarioHapticDefaults[key];
  if(base===undefined)return false;
  const pieces=Array.isArray(values)?values:[values];
  if(!rosarioValidHapticParts(pieces,Array.isArray(base)?base.length:1))return false;
  state.hapticPatternEdits[key]=pieces.length===1?pieces[0]:[...pieces];
  persist();
  return true;
};
window.rosarioResetHapticPattern=key=>{
  if(!(key in rosarioHapticDefaults))return;
  delete state.hapticPatternEdits[key];
  persist();
};
window.rosarioPreviewHapticPattern=key=>{
  const pattern=window.rosarioGetHapticPattern(key);
  if(pattern!==null)rosarioVibrate(pattern,true);
};
window.rosarioPreviewMysteryHaptic=mode=>{
  window.rosarioPreviewHapticPattern(mode in rosarioHapticDefaults?mode:'long');
};
function rosarioHaptic(fromIndex){
  if(!state.haptics)return;
  const current=steps[state.index];
  const movingForward=Number.isInteger(fromIndex)&&state.index===fromIndex+1;
  const enteringMystery=Number.isInteger(fromIndex)&&
    state.index>fromIndex&&current?.kind==='mystery';
  // El anuncio también usa el patrón configurado si se selecciona
  // otra cuenta grande con salto confirmado, no sólo en pasos consecutivos.
  // Los Glorias y las jaculatorias conservan su vibración doble.
  if(movingForward&&
    (current?.title==='Gloria'||current?.kind==='jaculatory'||
     current?.kind==='praise')){
    rosarioVibrate(window.rosarioGetHapticPattern('double'));
  }else if(enteringMystery){
    rosarioVibrate(window.rosarioGetHapticPattern(state.mysteryHapticMode)||1000);
  }else{
    rosarioVibrate(window.rosarioGetHapticPattern('normal'));
  }
}
function advance(){
  if(state.index>=steps.length)return;
  // Al reabrir con progreso guardado, el primer toque recupera
  // el encuadre Y avanza la oración; ya no consume un toque extra.
  window.rosarioPhysicalResumeFromCross?.();
  const previousIndex=state.index;
  state.index++;
  rosarioHaptic(previousIndex);
  render();
}
function show(html){const modal=$('modal');$('modalContent').innerHTML=html;if(!modal.open)modal.showModal();modal.scrollTop=0;requestAnimationFrame(()=>{if(modal.open)modal.scrollTop=0;})}$('modal').querySelector('.close').onclick=()=>$('modal').close();$('modal').onclick=e=>{if(e.target===$('modal'))$('modal').close()};$('next').onclick=advance;$('back').onclick=()=>{if(state.index>0){state.index--;rosarioHaptic();render()}};$('restart').onclick=reset;
function reset(){
  window.rosarioEnsureDailyProgress?.();
  const fromChaplet=state.chapletActive===true;
  show('<section class="rosario-restart-confirm"><h2>Reiniciar el Rosario</h2>'+
    '<p>'+(fromChaplet
      ?'¿Quieres volver al Rosario de hoy y comenzar desde el principio?'
      :'¿Quieres comenzar de nuevo el Rosario de hoy?')+
    ' Se perderá el progreso actual del Rosario.</p>'+
    '<div class="rosario-restart-actions">'+
      '<button type="button" id="cancelReset">Cancelar</button>'+
      '<button type="button" id="confirmReset">Reiniciar Rosario</button>'+
    '</div></section>');
  $('cancelReset').onclick=()=>$('modal').close();
  $('confirmReset').onclick=()=>{
    // Reiniciar únicamente el Rosario del día, sin borrar las preferencias.
    state.rosaryIndex=0;
    if(state.chapletActive===true&&window.rosarioChapletReturn){
      // Volver al Rosario conservando el progreso separado de la Coronilla.
      window.rosarioChapletReturn();
    }else{
      state.index=0;
    }
    state.pouchSessionStarted=false;
    state.pouchCompletedDate=null;
    window.rosarioPhysicalReset?.();
    document.dispatchEvent(new Event('rosario:progress-reset'));
    persist();
    render();
    if($('modal').open)$('modal').close();
  };
}
window.rosarioConfirmRestart=reset;
for(const mode of ['simple','guided'])$(mode).onclick=()=>{state.mode=mode;render()};$('theme').onclick=()=>{state.dark=!state.dark;render()};$('allMysteries').onclick=()=>show('<div class="eyebrow">Los misterios de hoy</div><h2>'+state.group+'</h2><ol>'+groups[state.group].map(x=>'<li>'+x+'</li>').join('')+'</ol>');$('prayers').onclick=()=>{show('<h2>Oraciones</h2><select id="prayerSelect">'+Object.keys(prayers).map(x=>'<option>'+x+'</option>').join('')+'</select><div class="prayer" id="reading"></div><p><a href="https://opusdei.org/es/prayers/section/?section1=25&section2=35#dm-prayer-145" target="_blank" rel="noopener">Devocionario de referencia · Opus Dei ↗</a></p>');$('reading').textContent=prayers[$('prayerSelect').value];$('prayerSelect').onchange=()=>$('reading').textContent=prayers[$('prayerSelect').value]};$('settings').onclick=()=>{show('<h2>Preferencias</h2><label for="groupSelect" class="settings-field-label">Misterios del día</label><select id="groupSelect">'+Object.keys(groups).map(x=>`<option ${x===state.group?'selected':''}>${x}</option>`).join('')+'</select><label>Vibración al avanzar<input type="checkbox" id="vibration" '+(state.haptics?'checked':'')+'></label><button class="advance" id="resetSettings">Reiniciar progreso</button>');$('vibration').onchange=e=>{state.haptics=e.target.checked;persist()};$('groupSelect').onchange=e=>{state.group=e.target.value;render()};$('resetSettings').onclick=()=>{$('modal').close();reset()}};
let timer,longHandled=false;$('beads').addEventListener('pointerdown',e=>{const b=e.target.closest('.bead');if(!b)return;longHandled=false;timer=setTimeout(()=>{longHandled=true;pick(Number(b.dataset.step))},500)});for(const event of ['pointerup','pointercancel','pointerleave'])$('beads').addEventListener(event,()=>clearTimeout(timer));$('beads').addEventListener('click',e=>{const b=e.target.closest('.bead');if(b&&!longHandled)pick(Number(b.dataset.step));longHandled=false});$('beads').addEventListener('keydown',e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();const b=e.target.closest('.bead');if(b)pick(Number(b.dataset.step))}});function pick(idx){
  if(!Number.isInteger(idx)||idx<0||idx>=steps.length)return;
  // La actual y la siguiente avanzan normalmente; la anterior
  // retrocede sin advertencia. Los saltos de dos o más sí confirman.
  if(idx===state.index||idx===state.index+1){advance();return;}
  if(idx===state.index-1){state.index=idx;rosarioHaptic();render();return;}
  show('<h2>Continuar desde esta cuenta</h2><p>Se ajustará el progreso hasta la oración seleccionada.</p><button class="advance" id="jump">Continuar desde aquí</button>');
  $('jump').onclick=()=>{
    const previousIndex=state.index;
    state.index=idx;
    rosarioHaptic(previousIndex);
    render();$('modal').close();
  };
}render();
