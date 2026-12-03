import{n as e}from"./rolldown-runtime-sJBDdmOt.js";import{n as t,r as n}from"./screen-DxfRllD2.js";var r;function i(){return(i=e((()=>{r=`<main class="phone">
  <MobileTopBar title="Fitbit Air" leading="back" back-label="Back to devices" />
  <p class="app-bar-sub">Connected · battery 82%</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md); gap: var(--cp-space-md);">
    <span class="label label-row">What it sends</span>
    <ul class="measure-list" id="measures">
      <li><span class="measure-text"><strong>Heart rate</strong><small>About once a second</small></span><span class="measure-value">139 bpm</span></li>
      <li><span class="measure-text"><strong>Steps</strong><small>Synced 4 minutes ago</small></span><span class="measure-value">4 812</span></li>
      <li><span class="measure-text"><strong>Battery</strong><small>Read when connected</small></span><span class="measure-value">82%</span></li>
    </ul>
    <span class="label label-row">Signal quality</span>
    <ul class="measure-list" id="signal">
      <li><span class="measure-text"><strong>Update rate</strong></span><span class="measure-value">1.0 / s</span></li>
      <li><span class="measure-text"><strong>Gaps</strong><small>No reading for more than 3 seconds</small></span><span class="measure-value">0</span></li>
    </ul>
    <div style="display: flex; gap: var(--cp-space-sm);">
      <MobileButton kind="secondary" size="md" class="text-button" style="border: 2px solid var(--cp-outline);">Disconnect</MobileButton>
      <button type="button" class="text-button text-button--danger">Forget this device</button>
    </div>
  </div>
</main>
`})))()}var a;function o(){return(o=e((()=>{a=`<main class="phone">
  <MobileTopBar title="Fitbit Air" leading="back" back-label="Back to devices" />
  <p class="app-bar-sub">Connected · battery 82%</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md); gap: var(--cp-space-md);">
    <section class="error-card" id="not-sharing" data-component="error-card" role="alert">
      <MobileIcon name="circle-exclamation-point" :size="20" />
      <div class="error-text"><strong>Not sharing heart rate</strong><span>The band is not sending it. In Google Health, turn on Share heart rate and Always visible.</span>
        <div class="error-actions"><button type="button" class="pill-button">Open Google Health</button><button type="button" class="pill-button">Check again</button></div></div>
    </section>
    <span class="label label-row">What it sends</span>
    <ul class="measure-list" id="measures">
      <li><span class="measure-text"><strong>Heart rate</strong><small>Last reading 2 minutes ago</small></span><span class="measure-value">—</span></li>
      <li><span class="measure-text"><strong>Steps</strong><small>Synced 4 minutes ago</small></span><span class="measure-value">4 812</span></li>
      <li><span class="measure-text"><strong>Battery</strong><small>Read when connected</small></span><span class="measure-value">82%</span></li>
    </ul>
    <div style="display: flex; gap: var(--cp-space-sm);">
      <MobileButton kind="secondary" size="md" class="text-button" style="border: 2px solid var(--cp-outline);">Disconnect</MobileButton>
      <button type="button" class="text-button text-button--danger">Forget this device</button>
    </div>
  </div>
</main>
`})))()}var s;function c(){return(c=e((()=>{s=`<main class="phone" style="--frame-height: 1320px;">
  <MobileTopBar title="Live data" leading="back" back-label="Back to devices" />
  <p class="app-bar-sub">What each device sends, and which one Live uses</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md);">
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Speed and distance">
      <button type="button" class="source-head source-head--link"><strong>Speed and distance</strong><span class="live-tag">live</span><MobileIcon name="chevron-right" :size="22" /></button>
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Foot pod</small></span><span class="source-value">9.8 km/h</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Foot pod</strong><small>Measured · 0.4 s ago</small></span><span class="source-value">9.8 km/h</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Home treadmill</strong><small>Measured · 1.0 s ago</small></span><span class="source-value">10.0 km/h</span></button>
    </div>
    <div class="source-card" data-component="source-card">
      <button type="button" class="source-head source-head--link"><strong>Heart rate</strong><span class="live-tag">live</span><MobileIcon name="chevron-right" :size="22" /></button>
      <div role="radiogroup" aria-label="Heart rate">
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Heart rate band</small></span><span class="source-value">142 bpm</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Heart rate band</strong><small>Chest · 0.4 s ago</small></span><span class="source-value">142 bpm</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Fitbit Air</strong><small>Wrist · 1.1 s ago</small></span><span class="source-value">139 bpm</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Home treadmill</strong><small>Grips · 2.0 s ago</small></span><span class="source-value">150 bpm</span></button>
      </div>
    </div>
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Cadence">
      <div class="source-head"><strong>Cadence</strong><span class="live-tag">live</span></div>
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Foot pod</strong><small>Measured · 0.4 s ago</small></span><span class="source-value">168 spm</span></button>
    </div>
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Incline">
      <div class="source-head"><strong>Incline</strong><span class="live-tag">live</span></div>
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Home treadmill</strong><small>Measured · 1.0 s ago</small></span><span class="source-value">1.0 %</span></button>
    </div>
    <div class="source-card" data-component="source-card">
      <button type="button" class="source-head source-head--link"><strong>Steps</strong><span class="live-tag">live</span><MobileIcon name="chevron-right" :size="22" /></button>
      <div role="radiogroup" aria-label="Steps">
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Phone pedometer</small></span><span class="source-value">4 802</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Phone pedometer</strong><small>Measured · live · carried phone only</small></span><span class="source-value">4 802</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Estimate from cadence</strong><small>Calculated · live · 0.82 m stride</small></span><span class="source-value">≈ 4 790</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Fitbit Air</strong><small>Measured · synced 4 min ago</small></span><span class="source-value">4 812</span></button>
      </div>
    </div>
  </div>
</main>
`})))()}var l;function u(){return(u=e((()=>{l=`<main class="phone">
  <MobileTopBar title="Heart rate" leading="back" back-label="Back to live data" />
  <p class="app-bar-sub">Tap a device to use it in Live</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md);">
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Heart rate source">
      <div class="source-head"><strong>Source</strong><span class="live-tag">live</span></div>
      <button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Heart rate band</small></span><span class="source-value">142 bpm</span></button>
      <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Heart rate band</strong><small>Chest · 0.4 s ago</small></span><span class="source-value">142 bpm</span></button>
      <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Fitbit Air</strong><small>Wrist · 1.1 s ago</small></span><span class="source-value">139 bpm</span></button>
      <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Home treadmill</strong><small>Grips · 2.0 s ago</small></span><span class="source-value">150 bpm</span></button>
    </div>
    <section class="source-card" data-component="compare-card" aria-labelledby="compare-title">
      <div class="source-head"><strong id="compare-title">Last 60 seconds</strong><span class="live-tag">live</span></div>
      <svg viewBox="0 0 330 130" class="compare-chart" role="img" aria-label="Heart rate of the three devices over the last 60 seconds: the band and the Fitbit Air agree within 3 bpm, the treadmill grips read higher and jump around.">
        <text x="0" y="10">bpm</text>
        <line x1="30" x2="330" y1="24" y2="24" class="grid" /><text x="0" y="28">160</text>
        <line x1="30" x2="330" y1="64" y2="64" class="grid" /><text x="0" y="68">140</text>
        <line x1="30" x2="330" y1="104" y2="104" class="grid" /><text x="0" y="108">120</text>
        <polyline class="line line--third" points="30,66 70,60 110,66 150,52 190,64 230,44 270,56 330,40" />
        <polyline class="line line--second" points="30,86 70,80 110,74 150,70 190,64 230,60 270,56 330,54" />
        <polyline class="line line--chosen" points="30,82 70,76 110,70 150,68 190,60 230,56 270,52 330,50" />
      </svg>
      <div class="chart-key"><span class="key--chosen"><i></i>Heart rate band</span><span><i></i>Fitbit Air</span><span class="key--third"><i></i>Home treadmill</span></div>
      <div class="source-foot"><span>Biggest gap between devices</span><strong>11 bpm</strong></div>
    </section>
  </div>
</main>
`})))()}var d;function f(){return(f=e((()=>{d=`<main class="phone">
  <MobileTopBar title="Speed and distance" leading="back" back-label="Back to live data" />
  <p class="app-bar-sub">Tap a device to use it in Live</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md);">
    <div class="source-card" data-component="source-card">
      <div class="source-head"><strong>Source</strong><span class="live-tag">live</span></div>
      <div role="radiogroup" aria-label="Speed source">
        <button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Foot pod</small></span><span class="source-value">9.8 km/h</span></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Foot pod</strong><small>Measured · 0.4 s ago</small></span><span class="source-value">9.8 km/h</span></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Home treadmill</strong><small>Measured · 1.0 s ago</small></span><span class="source-value">10.0 km/h</span></button>
      </div>
    </div>
    <div class="source-card" data-component="compare-card">
      <div class="source-head"><strong>Last 60 seconds</strong><span class="live-tag">live</span></div>
      <svg viewBox="0 0 330 130" class="compare-chart" role="img" aria-label="Speed of the foot pod and the home treadmill over the last 60 seconds: both stay within 0.3 km/h, the treadmill reads slightly higher."><line x1="30" x2="330" y1="24" y2="24" class="grid" /><text x="0" y="28">10.5</text><line x1="30" x2="330" y1="64" y2="64" class="grid" /><text x="0" y="68">10</text><line x1="30" x2="330" y1="104" y2="104" class="grid" /><text x="0" y="108">9.5</text><polyline class="line line--second" points="30,54 70,52 110,50 150,50 190,48 230,50 270,48 330,48" /><polyline class="line line--chosen" points="30,66 70,62 110,60 150,60 190,58 230,60 270,58 330,58" /></svg>
      <div class="chart-key"><span class="key--chosen"><i></i>Foot pod</span><span><i></i>Home treadmill</span></div>
      <div class="source-foot"><span>Biggest gap between devices</span><strong>0.3 km/h</strong></div>
    </div>
  </div>
</main>
`})))()}var p;function m(){return(m=e((()=>{p=`<main class="phone">
  <MobileTopBar title="Steps" leading="back" back-label="Back to live data" />
  <p class="app-bar-sub">Measured, synced or calculated</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md);">
    <div class="source-card" data-component="source-card">
      <div class="source-head"><strong>Source</strong><span class="live-tag">live</span></div>
      <div role="radiogroup" aria-label="Steps source">
        <button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Phone pedometer</small></span><span class="source-value">4 802</span></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Phone pedometer</strong><small>Measured · live · only while you carry the phone</small></span><span class="source-value">4 802</span></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Estimate from cadence</strong><small>Calculated · live · from the foot pod</small></span><span class="source-value">≈ 4 790</span></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Fitbit Air</strong><small>Measured · synced 4 min ago</small></span><span class="source-value">4 812</span></button>
      </div>
    </div>
    <div class="source-card" data-component="compare-card">
      <div class="source-head"><strong>Since the start</strong><span class="live-tag">live</span></div>
      <svg viewBox="0 0 330 130" class="compare-chart" role="img" aria-label="Steps counted since the start of the session by the phone, the estimate and the Fitbit Air: the three lines stay within 25 steps."><line x1="30" x2="330" y1="24" y2="24" class="grid" /><text x="0" y="28">5 000</text><line x1="30" x2="330" y1="64" y2="64" class="grid" /><text x="0" y="68">2 500</text><line x1="30" x2="330" y1="104" y2="104" class="grid" /><text x="0" y="108">0</text><polyline class="line line--third" points="30,104 330,26" /><polyline class="line line--second" points="30,104 330,27" /><polyline class="line line--chosen" points="30,104 330,28" /></svg>
      <div class="chart-key"><span class="key--chosen"><i></i>Phone pedometer</span><span><i></i>Fitbit Air</span><span class="key--third"><i></i>Estimate</span></div>
      <div class="source-foot"><span>Estimate against the Air</span><strong>−22 · 0.5 %</strong></div>
    </div>
    <span class="label label-row">Estimate</span>
    <button type="button" class="device-row" data-component="device-row"><span class="device-text"><strong style="font-size: 15px; line-height: 20px;">Stride length</strong><small>From your height · tap to calibrate</small></span><span class="measure-value">0.82 m</span><span class="chevron-right"><MobileIcon name="chevron-right" :size="22" /></span></button>
  </div>
</main>
`})))()}var h,g,_,v,y,b,x,S;function C(){return(C=e((()=>{t(),i(),o(),c(),u(),f(),m(),h={title:`Mobile/Screens/You/Live data and device page`,tags:[`!autodocs`,`draft`],parameters:{layout:`fullscreen`,mockup:{},docs:{canvas:{sourceState:`none`}}}},g={name:`Live data`,...n(s)},_={name:`Live data · heart rate`,...n(l)},v={name:`Live data · speed and distance`,...n(d)},y={name:`Live data · steps`,...n(p)},b={name:`Device page · sending`,...n(r)},x={name:`Device page · not sharing`,...n(a)},S=[`LiveData`,`LiveDataHeartRate`,`LiveDataSpeed`,`LiveDataSteps`,`DevicePageLive`,`DevicePageSilent`],g.parameters={...g.parameters,docs:{...g.parameters?.docs,source:{originalSource:`{
  name: "Live data",
  ...screen(screenLiveData)
}`,...g.parameters?.docs?.source},description:{story:`Settings · live data: one card per number, every device that sends it, one source picked.`,...g.parameters?.docs?.description}}},_.parameters={..._.parameters,docs:{..._.parameters?.docs,source:{originalSource:`{
  name: "Live data · heart rate",
  ...screen(screenLiveDataHeartRate)
}`,..._.parameters?.docs?.source},description:{story:`Settings · live data · heart rate: pick the source and compare the devices over the last minute.`,..._.parameters?.docs?.description}}},v.parameters={...v.parameters,docs:{...v.parameters?.docs,source:{originalSource:`{
  name: "Live data · speed and distance",
  ...screen(screenLiveDataSpeed)
}`,...v.parameters?.docs?.source},description:{story:`Settings · live data · speed and distance: pick the source and compare the devices over the last minute.`,...v.parameters?.docs?.description}}},y.parameters={...y.parameters,docs:{...y.parameters?.docs,source:{originalSource:`{
  name: "Live data · steps",
  ...screen(screenLiveDataSteps)
}`,...y.parameters?.docs?.source},description:{story:`Settings · live data · steps: measured, synced and calculated sources, and the stride length of the estimate.`,...y.parameters?.docs?.description}}},b.parameters={...b.parameters,docs:{...b.parameters?.docs,source:{originalSource:`{
  name: "Device page · sending",
  ...screen(screenDevicePageLive)
}`,...b.parameters?.docs?.source},description:{story:`Settings · device page: what the device sends and how steady its signal is.`,...b.parameters?.docs?.description}}},x.parameters={...x.parameters,docs:{...x.parameters?.docs,source:{originalSource:`{
  name: "Device page · not sharing",
  ...screen(screenDevicePageSilent)
}`,...x.parameters?.docs?.source},description:{story:`Settings · device page: the band is connected but not sharing heart rate.`,...x.parameters?.docs?.description}}}})))()}C();export{b as DevicePageLive,x as DevicePageSilent,g as LiveData,_ as LiveDataHeartRate,v as LiveDataSpeed,y as LiveDataSteps,S as __namedExportsOrder,h as default};