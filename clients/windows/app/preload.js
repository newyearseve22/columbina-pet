'use strict'
const {contextBridge,ipcRenderer}=require('electron')
const call=name=>(...args)=>ipcRenderer.invoke(name,...args)
const listen=name=>callback=>{
  const listener=(_,value)=>callback(value)
  ipcRenderer.on(name,listener)
  return ()=>ipcRenderer.removeListener(name,listener)
}
if(location.href==='moon://app/share.html'){
  contextBridge.exposeInMainWorld('sharePicker',{
    frame:call('share-frame'),finish:call('share-finish'),cancel:call('share-cancel')
  })
}else if(location.href==='moon://app/pet.html'){
  contextBridge.exposeInMainWorld('companion',{
    chat:call('pet-chat'),menu:call('pet-menu'),touch:call('pet-touch'),
    start:call('drag-start'),move:call('drag-move'),end:call('drag-end'),
    onTouch:listen('touch'),onMotion:listen('motion'),onSpeech:listen('speech')
  })
}else if(location.href==='moon://app/index.html'){
  contextBridge.exposeInMainWorld('desktop',{
    summary:call('summary'),status:call('status'),config:call('config'),saveConfig:call('save-config'),disconnect:call('disconnect'),
    probe:call('probe'),stopProbe:call('stop-probe'),reply:call('reply'),stop:call('stop'),
    newSession:call('new-session'),petMode:call('pet-mode'),capture:call('capture'),
    awake:call('awake'),notice:call('notice'),exportText:call('export'),
    options:call('desktop-settings'),setLogin:call('set-login'),setShortcut:call('shortcut'),copyShot:call('copy-shot'),hideChat:call('hide-chat'),fullChat:call('full-chat'),onMode:listen('window-mode'),onCapture:listen('request-capture'),onFocus:listen('focus-input')
  })
}
