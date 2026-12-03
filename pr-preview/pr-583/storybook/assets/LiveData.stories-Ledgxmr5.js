import{n as e}from"./rolldown-runtime-sJBDdmOt.js";import{n as t,r as n}from"./screen-BwPM2UW2.js";var r;function i(){return(i=e((()=>{r=`<main class="phone">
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
      <div class="source-head"><strong>Speed and distance</strong><span class="live-tag">live</span></div>
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Foot pod</small></span><span class="source-value">9.8 km/h</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Foot pod</strong><small>Measured · 0.4 s ago</small></span><span class="source-value">9.8 km/h</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Home treadmill</strong><small>Measured · 1.0 s ago</small></span><span class="source-value">10.0 km/h</span></button>
    </div>
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Heart rate">
      <div class="source-head"><strong>Heart rate</strong><span class="live-tag">live</span></div>
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Heart rate band</small></span><span class="source-value">142 bpm</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Heart rate band</strong><small>Chest · 0.4 s ago</small></span><span class="source-value">142 bpm</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Fitbit Air</strong><small>Wrist · 1.1 s ago</small></span><span class="source-value">139 bpm</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Home treadmill</strong><small>Grips · 2.0 s ago</small></span><span class="source-value">150 bpm</span></button>
      <button type="button" class="section-link" style="text-align: start;">Compare heart rate</button>
    </div>
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Cadence">
      <div class="source-head"><strong>Cadence</strong><span class="live-tag">live</span></div>
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Foot pod</strong><small>Measured · 0.4 s ago</small></span><span class="source-value">168 spm</span></button>
    </div>
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Incline">
      <div class="source-head"><strong>Incline</strong><span class="live-tag">live</span></div>
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Home treadmill</strong><small>Measured · 1.0 s ago</small></span><span class="source-value">1.0 %</span></button>
    </div>
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Steps">
      <div class="source-head"><strong>Steps</strong><span class="live-tag live-tag--later">mixed</span></div>
<button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Phone pedometer</small></span><span class="source-value">4 802</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Phone pedometer</strong><small>Measured · live · carried phone only</small></span><span class="source-value">4 802</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Estimate from cadence</strong><small>Calculated · live · 0.82 m stride</small></span><span class="source-value">≈ 4 790</span></button>
<button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Fitbit Air</strong><small>Measured · synced 4 min ago</small></span><span class="source-value">4 812</span></button>
      <button type="button" class="section-link" style="text-align: start;">Compare steps</button>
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
  <MobileTopBar title="Steps" leading="back" back-label="Back to live data" />
  <p class="app-bar-sub">Measured, synced or calculated</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md);">
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Steps source">
      <div class="source-head"><strong>Source</strong><span class="live-tag live-tag--later">mixed</span></div>
      <button type="button" role="radio" aria-checked="true" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Automatic</strong><small>Phone pedometer</small></span><span class="source-value">4 802</span></button>
      <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Phone pedometer</strong><small>Measured · live · only while you carry the phone</small></span><span class="source-value">4 802</span></button>
      <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Estimate from cadence</strong><small>Calculated · live · from the foot pod</small></span><span class="source-value">≈ 4 790</span></button>
      <button type="button" role="radio" aria-checked="false" class="source-row"><span class="radio" aria-hidden="true"></span><span class="source-text"><strong>Fitbit Air</strong><small>Measured · synced 4 min ago</small></span><span class="source-value">4 812</span></button>
      <div class="source-foot"><span>Estimate against the Air</span><strong>−22 · 0.5 %</strong></div>
    </div>
    <span class="label label-row">Estimate</span>
    <button type="button" class="device-row" data-component="device-row"><span class="device-text"><strong style="font-size: 15px; line-height: 20px;">Stride length</strong><small>From your height · tap to calibrate</small></span><span class="measure-value">0.82 m</span><span class="chevron-right"><MobileIcon name="chevron-right" :size="22" /></span></button>
  </div>
</main>
`})))()}var p,m,h,g,_,v,y;function b(){return(b=e((()=>{t(),i(),o(),c(),u(),f(),p={title:`Mobile/Screens/You/Live data and device page`,tags:[`!autodocs`,`draft`],parameters:{layout:`fullscreen`,mockup:{},docs:{canvas:{sourceState:`none`}}}},m={name:`Live data`,...n(s)},h={name:`Live data · heart rate`,...n(l)},g={name:`Live data · steps`,...n(d)},_={name:`Device page · sending`,...n(r)},v={name:`Device page · not sharing`,...n(a)},y=[`LiveData`,`LiveDataHeartRate`,`LiveDataSteps`,`DevicePageLive`,`DevicePageSilent`],m.parameters={...m.parameters,docs:{...m.parameters?.docs,source:{originalSource:`{
  name: "Live data",
  ...screen(screenLiveData)
}`,...m.parameters?.docs?.source},description:{story:`Settings · live data: one card per number, every device that sends it, one source picked.`,...m.parameters?.docs?.description}}},h.parameters={...h.parameters,docs:{...h.parameters?.docs,source:{originalSource:`{
  name: "Live data · heart rate",
  ...screen(screenLiveDataHeartRate)
}`,...h.parameters?.docs?.source},description:{story:`Settings · live data · heart rate: pick the source and compare the devices over the last minute.`,...h.parameters?.docs?.description}}},g.parameters={...g.parameters,docs:{...g.parameters?.docs,source:{originalSource:`{
  name: "Live data · steps",
  ...screen(screenLiveDataSteps)
}`,...g.parameters?.docs?.source},description:{story:`Settings · live data · steps: measured, synced and calculated sources side by side.`,...g.parameters?.docs?.description}}},_.parameters={..._.parameters,docs:{..._.parameters?.docs,source:{originalSource:`{
  name: "Device page · sending",
  ...screen(screenDevicePageLive)
}`,..._.parameters?.docs?.source},description:{story:`Settings · device page: what the device sends and how steady its signal is.`,..._.parameters?.docs?.description}}},v.parameters={...v.parameters,docs:{...v.parameters?.docs,source:{originalSource:`{
  name: "Device page · not sharing",
  ...screen(screenDevicePageSilent)
}`,...v.parameters?.docs?.source},description:{story:`Settings · device page: the band is connected but not sharing heart rate.`,...v.parameters?.docs?.description}}}})))()}b();export{_ as DevicePageLive,v as DevicePageSilent,m as LiveData,h as LiveDataHeartRate,g as LiveDataSteps,y as __namedExportsOrder,p as default};