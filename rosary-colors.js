/* Temas de color del Rosario: clásico, misionero y misterios.
   No modifica el progreso, el texto ni el desplazamiento nativo. */
(() => {
  'use strict';

  const missionary = [
    {name:'África', color:'#23845E', border:'#23845E', label:'#FFFFFF'},
    {name:'América', color:'#BD3948', border:'#BD3948', label:'#FFFFFF'},
    {name:'Europa', color:'#FAF9F6', border:'#9BA19D', label:'#37413C'},
    {name:'Oceanía', color:'#365DAB', border:'#365DAB', label:'#FFFFFF'},
    {name:'Asia', color:'#DEB82C', border:'#D3AA22', label:'#453816'}
  ];
  const defaultVariants = {
    Dolorosos:'purple', Luminosos:'gold', Gozosos:'sky', Gloriosos:'pearl'
  };

  // Cada tema tiene una variante clara y otra oscura, con colores de
  // cuentas, contraste, fondo y acento ajustados por separado.
  const palettes = {
    Dolorosos: {
      purple: {
        label:'Morado', sample:'#76579B',
        light:{bg:'#F5EFF8',surface:'#FFF9FF',text:'#3B3341',subtle:'#EDE0F2',bead:'#76579B',outline:'#694C89',beadLabel:'#FFFFFF',active:'#AD81C8',activeFill:'#654580',link:'#9780AB'},
        dark:{bg:'#211B2B',surface:'#2F263A',text:'#EEE7F3',subtle:'#392C45',bead:'#9F7BBD',outline:'#B696D1',beadLabel:'#211B2B',active:'#DBB5F1',activeFill:'#694C82',link:'#79638E'}
      },
      red: {
        label:'Rojo',sample:'#B54D61',
        light:{bg:'#FAF0F2',surface:'#FFF9FA',text:'#443137',subtle:'#F5DFE4',bead:'#B54D61',outline:'#A63F55',beadLabel:'#FFFFFF',active:'#C46B7D',activeFill:'#8E3547',link:'#AF7B83'},
        dark:{bg:'#2B1C23',surface:'#37252D',text:'#F6E9EC',subtle:'#492C35',bead:'#C66E80',outline:'#DA92A0',beadLabel:'#251A1E',active:'#F4B2BE',activeFill:'#944A5B',link:'#965C6C'}
      }
    },
    Luminosos: {
      gold: {
        label:'Dorado',sample:'#BC922D',
        light:{bg:'#FCF7E9',surface:'#FFFBF0',text:'#413927',subtle:'#F8ECCB',bead:'#EFBF04',outline:'#A58025',beadLabel:'#29210F',active:'#866111',activeFill:'#EDD18A',link:'#B49B63'},
        dark:{bg:'#292316',surface:'#36301F',text:'#F5EEDB',subtle:'#433820',bead:'#EFBF04',outline:'#E9CB7D',beadLabel:'#30240D',active:'#FFE5A3',activeFill:'#775D29',link:'#897241'}
      },
      yellow: {
        label:'Amarillo',sample:'#E0BB4C',
        light:{bg:'#FFFAEB',surface:'#FFFDF5',text:'#473D26',subtle:'#F7EDC6',bead:'#E0BB4C',outline:'#C9A232',beadLabel:'#3C3218',active:'#937218',activeFill:'#F5DE97',link:'#B9A05C'},
        dark:{bg:'#2D2819',surface:'#393323',text:'#F7EED4',subtle:'#4C4125',bead:'#EDCC70',outline:'#FFE29A',beadLabel:'#3E2F0E',active:'#FFEABB',activeFill:'#907130',link:'#8D7845'}
      }
    },
    Gozosos: {
      sky: {
        label:'Celeste',sample:'#70B9DE',
        light:{bg:'#ECF7FB',surface:'#F9FDFF',text:'#2D444E',subtle:'#DDEEF5',bead:'#70B9DE',outline:'#4A9BC8',beadLabel:'#173F52',active:'#2679A6',activeFill:'#CAE8F7',link:'#7AAABE'},
        dark:{bg:'#14242D',surface:'#20333E',text:'#E2F2F9',subtle:'#2A4552',bead:'#5EACD3',outline:'#8ACAE9',beadLabel:'#173440',active:'#A5E0FC',activeFill:'#397DA2',link:'#517E92'}
      },
      blue: {
        label:'Azul',sample:'#387BB9',
        light:{bg:'#EDF3FC',surface:'#FAFCFF',text:'#2A3E55',subtle:'#E0EAF8',bead:'#387BB9',outline:'#266AA7',beadLabel:'#FFFFFF',active:'#225C96',activeFill:'#A9CCEA',link:'#7498BE'},
        dark:{bg:'#142337',surface:'#20334B',text:'#E5EFFA',subtle:'#2A425A',bead:'#659FD6',outline:'#8CBDEE',beadLabel:'#172B40',active:'#B1D9FF',activeFill:'#3A6B99',link:'#567DA9'}
      }
    },
    Gloriosos: {
      pearl: {
        label:'Blanco perla',sample:'#F7F6F1',
        light:{bg:'#F4F4F0',surface:'#FFFFFF',text:'#3B4645',subtle:'#EAECE9',bead:'#F7F6F1',outline:'#929D99',beadLabel:'#586460',active:'#A7844E',activeFill:'#E8D7B7',link:'#ADB3AD'},
        dark:{bg:'#202629',surface:'#2B3335',text:'#ECEFEE',subtle:'#323C3E',bead:'#DADFD9',outline:'#AEB6AF',beadLabel:'#36423C',active:'#ECD1A0',activeFill:'#8A7A5D',link:'#7B8987'}
      }
    }
  };

  const modes = ['mystery','missionary','classic'];
  const paletteGroups = ['Dolorosos','Luminosos','Gozosos','Gloriosos'];

  function validMode(value) {
    return modes.includes(value) ? value : 'mystery';
  }
  function normaliseVariants(value) {
    const result = {};
    paletteGroups.forEach(group => {
      const proposed = value && typeof value === 'object' ? value[group] : null;
      result[group] = palettes[group][proposed] ? proposed : defaultVariants[group];
    });
    return result;
  }
  // Guardar un color por estado y por tema. Ausencia/null conserva las
  // tintas originales, incluso en los modos Misionero y Misterios.
  function normaliseNumberColors(value){
    const normalized={light:{pending:null,completed:null},
      dark:{pending:null,completed:null}};
    for(const theme of ['light','dark']){
      const source=value&&typeof value==='object'?value[theme]:null;
      for(const key of ['pending','completed']){
        const color=source&&typeof source==='object'?source[key]:null;
        if(typeof color==='string'&&/^#[0-9a-f]{6}$/i.test(color))
          normalized[theme][key]=color.toUpperCase();
      }
    }
    return normalized;
  }
  function selection(group,variants,dark) {
    const supported = palettes[group] ? group : 'Gloriosos';
    const variant = palettes[supported][variants[supported]] ?
      variants[supported] : defaultVariants[supported];
    const definition = palettes[supported][variant];
    return {...definition[dark?'dark':'light'], name:definition.label};
  }
  // Tinta contrastante sobre el acento variable (incluidos morado claro,
  // dorado oscuro y blanco perla). La tarjeta no debe perder legibilidad.
  function readableAccentInk(hex){
    const channels=(String(hex).match(/[0-9a-f]{2}/gi)||[]).slice(0,3)
      .map(value=>parseInt(value,16)/255);
    if(channels.length!==3)return '#FFFFFF';
    const linear=channels.map(value=>value<=.04045?
      value/12.92:Math.pow((value+.055)/1.055,2.4));
    const luminance=.2126*linear[0]+.7152*linear[1]+.0722*linear[2];
    return luminance>.179?'#1B1B1B':'#FFFFFF';
  }

  document.addEventListener('DOMContentLoaded', () => {
    state.rosaryColorMode = validMode(state.rosaryColorMode);
    state.rosaryColorVariants = normaliseVariants(state.rosaryColorVariants);
    state.rosaryBeadNumberColors=normaliseNumberColors(state.rosaryBeadNumberColors);

    const stylesheet = document.createElement('link');
    stylesheet.rel = 'stylesheet';
    stylesheet.href = 'rosary-colors.css?v=20261201-5';
    document.head.append(stylesheet);

    const beads = [...chain.querySelectorAll('.focus-bead')];
    beads.forEach(bead => {
      const index = Number(bead.dataset.bead);
      const group = missionary[Math.min(4,Math.floor(index/11))];
      bead.style.setProperty('--mission-color',group.color);
      bead.style.setProperty('--mission-border',group.border);
      bead.style.setProperty('--mission-text',group.label);
    });
    const stops = [...chain.querySelectorAll('#focusGlow stop')];
    const themeMeta = document.querySelector('meta[name="theme-color"]');

    function applyColors() {
      const mode = validMode(state.rosaryColorMode);
      const colors = selection(state.group,state.rosaryColorVariants,Boolean(state.dark));
      // La vista previa muestra el color real de la cuenta. En el rosario
      // físico, la cuenta activa de los luminosos debe usar ese mismo
      // tono y no el relleno tenue reservado antes para el resaltado.
      const activeFill=state.group==='Luminosos'?colors.bead:colors.activeFill;
      document.body.dataset.rosaryColorMode=mode;
      const numberTheme=state.dark?'dark':'light';
      const numberColors=state.rosaryBeadNumberColors[numberTheme];
      for(const [key,setting] of [
        ['pending','rosaryNumberPending'],
        ['completed','rosaryNumberCompleted']
      ]){
        const color=numberColors[key];
        document.body.dataset[setting]=color?'custom':'default';
        const property='--rosary-number-'+key;
        if(color)document.body.style.setProperty(property,color);
        else document.body.style.removeProperty(property);
      }
      // Contorno del personaje y de su codo: siempre toma el color del rosario.
      // También se actualiza al cambiar misterio, modo, variante o tema oscuro.
      const currentBead=Number(steps[state.index]?.bead);
      const missionarySection=Math.max(0,Math.min(4,
        Math.floor((Number.isFinite(currentBead)?currentBead:0)/11)));
      const lambInk=mode==='mystery' ? colors.outline :
        mode==='missionary' ? missionary[missionarySection].border :
        state.dark ? '#C3A982' : '#947960';
      // Tokens que también consumen las tarjetas «¿Sabías que…?».
      // Se actualizan en cada render: misterio, variante y modo claro/oscuro.
      const missionTone=missionary[missionarySection];
      document.body.style.setProperty('--rosario-tip-on-accent',
        readableAccentInk(colors.active));
      document.body.style.setProperty('--rosario-tip-mission-accent',missionTone.color);
      document.body.style.setProperty('--rosario-tip-mission-ink',missionTone.label);
      // Cada modo usa su contorno real. La ilustración aprobada tiene
      // variantes PNG ya procesadas, una para cada borde de las paletas.
      // Ojos, nariz, boca, cabello, piel y camisa no reciben filtros.
      document.body.style.setProperty('--rosario-lamb-ink',lambInk);
      window.rosarioSetLambInk?.(lambInk);
      if(mode==='mystery'){
        const cssMap = {
          '--rc-bg':colors.bg,'--rc-surface':colors.surface,
          '--rc-text':colors.text,'--rc-subtle':colors.subtle,
          '--rc-bead':colors.bead,'--rc-outline':colors.outline,
          '--rc-bead-label':colors.beadLabel,
          '--rc-active-fill':activeFill,
          '--rc-accent':colors.active,'--rc-link':colors.link
        };
        Object.entries(cssMap).forEach(([key,value])=>
          document.body.style.setProperty(key,value));
      }
      const glow=mode==='mystery' ? colors.active : '#D8B66F';
      stops.forEach(stop=>stop.setAttribute('stop-color',glow));
      if(themeMeta)themeMeta.setAttribute('content',
        mode==='mystery' ? colors.bg : (state.dark?'#171E19':'#F6F4EF'));
    }

    // El render existente ya se invoca cuando se cambia de misterio o de día.
    // Este envoltorio conserva todos los módulos anteriores de la aplicación.
    const previousRender = render;
    render = function() {
      previousRender();
      applyColors();
      refreshSettings();
    };

    function swatch(color) {
      const dot=document.createElement('span');
      dot.className='rosary-color-dot';
      dot.style.background=color;
      if(color.toUpperCase()==='#FAF9F6' || color.toUpperCase()==='#F7F6F1')
        dot.style.borderColor='#9BA19D';
      return dot;
    }
    function addMode(mode,label,swatches,list) {
      const row=document.createElement('label');
      row.className='rosary-colors-mode';
      const radio=document.createElement('input');
      radio.type='radio';radio.name='rosaryColorMode';radio.value=mode;
      radio.checked=state.rosaryColorMode===mode;
      const title=document.createElement('span');
      title.className='mode-label';
      title.textContent=label;
      const dots=document.createElement('span');
      dots.className='rosary-color-dots';
      swatches.forEach(color=>dots.append(swatch(color)));
      row.append(radio,title,dots);
      radio.onchange=()=>{
        if(!radio.checked)return;
        state.rosaryColorMode=mode;
        persist();
        render();
        refreshSettings();
      };
      list.append(row);
      return row;
    }
    let refreshSettings=()=>{};
    function insertSettings(){
      const root=$('modalContent');
      if(!root || !root.querySelector('#groupSelect'))return;
      const fieldset=document.createElement('fieldset');
      fieldset.className='rosary-colors-settings';
      const legend=document.createElement('legend');
      legend.textContent='Colores del rosario';
      const list=document.createElement('div');
      list.className='rosary-colors-mode-list';
      const myst=addMode('mystery','Según los misterios',
        ['#76579B','#BC922D','#70B9DE','#F7F6F1'],list);
      const mission=addMode('missionary','Misionero',missionary.map(item=>item.color),list);
      const classic=addMode('classic','Clásico',['#B79355'],list);

      const variations=document.createElement('div');
      variations.className='rosary-colors-variants';
      const heading=document.createElement('h3');
      heading.textContent='Variantes para cada grupo';
      variations.append(heading);
      const variants=new Map();
      paletteGroups.forEach(group=>{
        const row=document.createElement('label');
        row.className='rosary-color-variant';
        const sample=swatch(palettes[group][state.rosaryColorVariants[group]].sample);
        sample.setAttribute('aria-hidden','true');
        const name=document.createElement('span');name.textContent=group;
        row.append(sample,name);
        const options=Object.entries(palettes[group]);
        if(options.length>1){
          const selector=document.createElement('select');
          selector.setAttribute('aria-label','Color de los misterios '+group.toLowerCase());
          options.forEach(([key,definition])=>{
            const option=document.createElement('option');
            option.value=key;option.textContent=definition.label;
            selector.append(option);
          });
          selector.value=state.rosaryColorVariants[group];
          selector.onchange=()=>{
            state.rosaryColorVariants[group]=selector.value;
            persist();render();refreshSettings();
          };
          variants.set(group,{selector,sample});
          row.append(selector);
        }else{
          const name=document.createElement('small');
          name.textContent='Blanco perla';
          row.append(name);
          variants.set(group,{sample});
        }
        variations.append(row);
      });

      const preview=document.createElement('div');
      preview.className='rosary-color-preview';
      preview.setAttribute('aria-label','Vista previa de los colores seleccionados');
      const previewBeads=document.createElement('div');
      previewBeads.className='rosary-color-preview-beads';
      const dots=[];
      for(let i=0;i<5;i++){
        const bead=document.createElement('span');
        bead.className='rosary-color-preview-bead';
        bead.textContent=(i+1);
        if(i===2)bead.classList.add('is-active');
        previewBeads.append(bead);
        dots.push(bead);
      }
      const caption=document.createElement('div');
      caption.className='rosary-color-preview-caption';
      preview.append(previewBeads,caption);

      // Apariencia: filas compactas, sin el color picker nativo del
      // navegador/Android. Paleta discreta + código HEX opcional.
      // Las preferencias de claro/oscuro y de progreso no cambian.
      const numberSettings=document.createElement('section');
      numberSettings.className='rosary-bead-number-settings';
      const numberHeading=document.createElement('h3');
      numberHeading.textContent='Números de las cuentas';
      const themeCaption=document.createElement('small');
      themeCaption.className='rosary-bead-number-theme';
      numberSettings.append(numberHeading,themeCaption);
      const numberControls={};
      const colorPalette=[
        {name:'Carbón',hex:'#1B211D'},
        {name:'Pizarra',hex:'#454D47'},
        {name:'Gris',hex:'#777E7A'},
        {name:'Plata',hex:'#B4B8B3'},
        {name:'Marfil',hex:'#E5E0D6'},
        {name:'Blanco',hex:'#FAF8F3'},
        {name:'Arena',hex:'#C9B89A'},
        {name:'Dorado',hex:'#D6B87D'},
        {name:'Salvia',hex:'#82A798'},
        {name:'Azul',hex:'#769BB0'},
        {name:'Lavanda',hex:'#AA92BD'},
        {name:'Rosa',hex:'#C99DA7'}
      ];
      const colorName=hex=>colorPalette.find(item=>item.hex===hex)?.name||hex;
      const defaultNumberColor=key=>{
        if(key==='pending')return state.dark?'#1B211D':'#454D47';
        if(state.dark)return '#E5E0D6';
        const mode=validMode(state.rosaryColorMode);
        if(mode==='mystery')return selection(state.group,
          state.rosaryColorVariants,false).beadLabel;
        if(mode==='missionary')return missionary[0].label;
        return '#776B55';
      };
      const modal=$('modal');
      const overlay=document.createElement('div');
      overlay.className='rosario-number-overlay';
      overlay.hidden=true;
      const sheet=document.createElement('section');
      sheet.className='rosario-number-sheet';
      sheet.setAttribute('role','dialog');
      sheet.setAttribute('aria-modal','true');
      sheet.setAttribute('aria-labelledby','rosarioNumberSheetTitle');
      overlay.append(sheet);
      modal.append(overlay);
      let origin=null;
      function closeNumberSheet(focus=true){
        if(overlay.hidden)return;
        overlay.hidden=true;
        sheet.replaceChildren();
        if(focus&&origin?.isConnected)origin.focus({preventScroll:true});
        origin=null;
      }
      window.rosarioCloseNumberSheet=()=>{
        if(overlay.hidden)return false;
        closeNumberSheet();
        return true;
      };
      overlay.addEventListener('click',event=>{
        if(event.target===overlay)closeNumberSheet();
      });
      overlay.addEventListener('keydown',event=>{
        if(event.key==='Escape'){
          event.preventDefault();event.stopPropagation();closeNumberSheet();
          return;
        }
        if(event.key!=='Tab')return;
        const tabbable=[...sheet.querySelectorAll('button:not(:disabled),input:not(:disabled)')];
        if(!tabbable.length)return;
        if(event.shiftKey&&document.activeElement===tabbable[0]){
          event.preventDefault();tabbable[tabbable.length-1].focus();
        }else if(!event.shiftKey&&document.activeElement===tabbable[tabbable.length-1]){
          event.preventDefault();tabbable[0].focus();
        }
      });
      modal.addEventListener('close',()=>{
        closeNumberSheet(false);
        overlay.remove();
        window.rosarioCloseNumberSheet=null;
      },{once:true});
      function openNumberSheet(key,trigger){
        if(!overlay.hidden)closeNumberSheet(false);
        origin=trigger;
        const theme=state.dark?'dark':'light';
        const selected=state.rosaryBeadNumberColors[theme][key];
        const headingText=key==='pending'?'Cuentas pendientes':'Recorridas y actual';
        const save=color=>{
          state.rosaryBeadNumberColors[theme][key]=color;
          persist();render();
          closeNumberSheet();
        };
        sheet.replaceChildren();
        const header=document.createElement('div');
        header.className='rosario-number-header';
        const heading=document.createElement('div');
        const kicker=document.createElement('small');
        kicker.textContent=state.dark?'Modo oscuro':'Modo claro';
        const title=document.createElement('h2');
        title.id='rosarioNumberSheetTitle';
        title.textContent=headingText;
        heading.append(kicker,title);
        const dismiss=document.createElement('button');
        dismiss.type='button';
        dismiss.className='rosario-number-close';
        dismiss.setAttribute('aria-label','Cerrar selector de color');
        dismiss.innerHTML='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18"/></svg>';
        dismiss.onclick=()=>closeNumberSheet();
        header.append(heading,dismiss);
        const content=document.createElement('div');
        content.className='rosario-number-body';
        const automatic=document.createElement('button');
        automatic.type='button';
        automatic.className='rosario-number-auto';
        automatic.classList.toggle('is-selected',!selected);
        automatic.setAttribute('aria-pressed',String(!selected));
        const autoSwatch=document.createElement('span');
        autoSwatch.className='rosario-number-auto-swatch';
        autoSwatch.style.background=defaultNumberColor(key);
        const automaticLabel=document.createElement('span');
        automaticLabel.textContent='Color automático';
        const autoCheck=document.createElement('span');
        autoCheck.className='rosario-number-check';
        autoCheck.textContent='✓';
        automatic.append(autoSwatch,automaticLabel,autoCheck);
        automatic.onclick=()=>save(null);
        const gridLabel=document.createElement('div');
        gridLabel.className='rosario-number-section-label';
        gridLabel.textContent='Paleta';
        const grid=document.createElement('div');
        grid.className='rosario-number-palette';
        grid.setAttribute('role','group');
        grid.setAttribute('aria-label','Colores sugeridos');
        colorPalette.forEach(item=>{
          const button=document.createElement('button');
          button.type='button';
          button.className='rosario-number-choice';
          button.classList.toggle('is-selected',selected===item.hex);
          button.setAttribute('aria-label',item.name+', '+item.hex);
          button.setAttribute('aria-pressed',String(selected===item.hex));
          const chip=document.createElement('span');
          chip.className='rosario-number-choice-chip';
          chip.style.background=item.hex;
          const name=document.createElement('span');
          name.className='rosario-number-choice-label';
          name.textContent=item.name;
          button.append(chip,name);
          button.onclick=()=>save(item.hex);
          grid.append(button);
        });
        const custom=document.createElement('div');
        custom.className='rosario-number-custom';
        const customTitle=document.createElement('label');
        customTitle.textContent='Otro color · HEX';
        const customInput=document.createElement('input');
        customInput.type='text';
        customInput.inputMode='text';
        customInput.maxLength=7;
        customInput.autocapitalize='characters';
        customInput.autocomplete='off';
        customInput.spellcheck=false;
        customInput.placeholder='#E5E0D6';
        customInput.setAttribute('aria-label','Color personalizado en hexadecimal');
        customInput.value=selected||'';
        customTitle.append(customInput);
        const apply=document.createElement('button');
        apply.type='button';
        apply.className='rosario-number-apply';
        apply.textContent='Aplicar';
        const hexValue=()=>{
          const raw=customInput.value.trim();
          return /^#?[0-9a-f]{6}$/i.test(raw)
            ?('#'+raw.replace(/^#/,'').toUpperCase()):null;
        };
        const validate=()=>{apply.disabled=!hexValue();};
        customInput.addEventListener('input',validate);
        customInput.addEventListener('keydown',event=>{
          if(event.key==='Enter'&&hexValue()){
            event.preventDefault();
            save(hexValue());
          }
        });
        apply.onclick=()=>{
          const color=hexValue();
          if(color)save(color);
        };
        validate();
        custom.append(customTitle,apply);
        content.append(automatic,gridLabel,grid,custom);
        sheet.append(header,content);
        overlay.hidden=false;
        const selectedButton=sheet.querySelector('.rosario-number-choice.is-selected')||
          (selected?customInput:automatic);
        selectedButton.focus({preventScroll:true});
      }
      for(const [key,title] of [
        ['pending','Pendientes'],
        ['completed','Recorridas y actual']
      ]){
        const button=document.createElement('button');
        button.type='button';
        button.className='rosary-bead-number-row';
        const name=document.createElement('span');
        name.className='rosary-bead-number-label';
        name.textContent=title;
        const selection=document.createElement('span');
        selection.className='rosary-bead-number-selection';
        const swatch=document.createElement('span');
        swatch.className='rosary-bead-number-swatch';
        swatch.setAttribute('aria-hidden','true');
        const value=document.createElement('span');
        value.className='rosary-bead-number-value';
        const chevron=document.createElement('span');
        chevron.className='rosary-bead-number-chevron';
        chevron.setAttribute('aria-hidden','true');
        selection.append(swatch,value,chevron);
        button.append(name,selection);
        button.onclick=()=>openNumberSheet(key,button);
        numberSettings.append(button);
        numberControls[key]={button,swatch,value};
      }
      fieldset.append(legend,list,variations,numberSettings,preview);
      root.insertBefore(fieldset,root.querySelector('.rosario-preferences-group'));

      refreshSettings=()=>{
        if(!fieldset.isConnected)return;
        const mode=validMode(state.rosaryColorMode);
        for(const [entry,label] of [
          ['classic',classic],['missionary',mission],['mystery',myst]
        ]){
          label.classList.toggle('selected',mode===entry);
          label.querySelector('input').checked=mode===entry;
        }
        variations.hidden=mode!=='mystery';
        variants.forEach((data,group)=>{
          const variant=state.rosaryColorVariants[group];
          data.sample.style.background=palettes[group][variant].sample;
          if(data.selector)data.selector.value=variant;
        });
        const palette=selection(state.group,state.rosaryColorVariants,Boolean(state.dark));
        const activeTheme=state.dark?'dark':'light';
        const numberChoice=state.rosaryBeadNumberColors[activeTheme];
        themeCaption.textContent=(state.dark?'Modo oscuro':'Modo claro')+
          ' · colores independientes';
        for(const key of ['pending','completed']){
          const control=numberControls[key];
          const chosen=numberChoice[key];
          control.swatch.style.background=chosen||defaultNumberColor(key);
          control.value.textContent=chosen?colorName(chosen):'Automático';
          control.button.setAttribute('aria-label',
            (key==='pending'?'Cuentas pendientes':'Recorridas y actual')+
            ', '+control.value.textContent+'. Elegir color');
        }
        const background=mode==='mystery'?palette.bg:
          (state.dark?'#171E19':'#F6F4EF');
        const foreground=mode==='mystery'?palette.text:
          (state.dark?'#E7E6DD':'#343C36');
        preview.style.setProperty('--preview-bg',background);
        preview.style.setProperty('--preview-text',foreground);
        const tones=mode==='missionary'
          ? missionary.map(item=>({fill:item.color,border:item.border,text:item.label}))
          : dots.map(()=>mode==='mystery'
            ? {fill:palette.bead,border:palette.outline,text:palette.beadLabel}
            : {fill:state.dark?'#54472E':'#F0E1C5',border:'#B79355',
              text:state.dark?'#F4E3C4':'#594B33'});
        dots.forEach((dot,i)=>{
          const tone=tones[i];
          dot.style.background=tone.fill;
          dot.style.borderColor=tone.border;
          const completed=i<=2;
          const custom=numberChoice[completed?'completed':'pending'];
          dot.style.color=custom|| (completed
            ?(state.dark?'#E5E0D6':tone.text)
            :(state.dark?'#1B211D':'#454D47'));
          dot.style.setProperty('--preview-active',
            mode==='mystery'?palette.active:'#C6A466');
        });
        const suffix=mode==='mystery'
          ? state.group+' · '+palette.name
          : mode==='missionary'?'Verde · rojo · blanco · azul · amarillo'
            :'Dorado original';
        caption.textContent=suffix+' · '+(state.dark?'Fondo oscuro':'Fondo claro');
      };
      $('groupSelect')?.addEventListener('change',()=>refreshSettings());
      refreshSettings();
    }

    const priorSettings=$('settings').onclick;
    $('settings').onclick=function(event){
      priorSettings.call(this,event);
      insertSettings();
    };

    render();
  });
})();
