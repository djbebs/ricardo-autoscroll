'use strict';
// Reopen the existing controller rather than starting a second run.
let opening=false;
chrome.action.onClicked.addListener(async()=>{
 if(opening)return;opening=true;
 try{const {dashboardTabId}=await chrome.storage.session.get('dashboardTabId');if(Number.isInteger(dashboardTabId)){try{const t=await chrome.tabs.get(dashboardTabId);if(t.url===chrome.runtime.getURL('dashboard.html')||(!t.url&&t.status==='complete')){await chrome.windows.update(t.windowId,{focused:true});await chrome.tabs.update(t.id,{active:true});return;}}catch{}}
 const tab=await chrome.tabs.create({url:chrome.runtime.getURL('dashboard.html')});await chrome.storage.session.set({dashboardTabId:tab.id});}finally{opening=false;}
});
