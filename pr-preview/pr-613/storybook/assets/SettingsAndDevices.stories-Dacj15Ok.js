import{n as e}from"./rolldown-runtime-sJBDdmOt.js";import{n as t,r as n}from"./screen-ClrxuW__.js";var r;function i(){return(i=e((()=>{r=`<main class="phone">
  <MobileTopBar title="Add a device" leading="back" back-label="Back to devices" />
  <div class="settings-body" style="padding-top: var(--cp-space-md); gap: var(--cp-space-md);">
    <section class="search-card" id="search">
      <MobilePoulpyLoader :size="112" label="Poulpy is searching for devices" />
      <h2 role="status">Searching nearby devices…</h2>
      <p>Treadmills, foot pods and heart rate bands. Wake your device up and stay close to it.</p>
      <MobileButton kind="secondary" size="md">Stop searching</MobileButton>
    </section>
    <span class="label label-row">Found nearby</span>
    <article class="device-row" data-component="device-row"><span class="device-icon device-icon--sm" aria-hidden="true"><MobileIcon name="gauge" :size="22" /></span><span class="device-text" style="gap: var(--cp-space-xs);"><strong>Home treadmill</strong><span class="kind-tag">Treadmill</span></span><MobileButton size="sm">Add</MobileButton></article>
    <article class="device-row" data-component="device-row"><span class="device-icon device-icon--sm device-icon--off" aria-hidden="true"><MobileIcon name="bluetooth" :size="22" /></span><span class="device-text" style="gap: var(--cp-space-xs);"><strong>Heart rate band</strong><span class="kind-tag">Heart rate</span></span></article>
    <span class="lead">Devices you already added are not listed here.</span>
  </div>
  <MobileNavBar active="you" />
</main>
`})))()}var a;function o(){return(o=e((()=>{a=`<main class="phone">
  <MobileTopBar title="Fitbit Air" leading="back" back-label="Back to devices" />
  <p class="app-bar-sub">Connected · battery 82%</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md); gap: var(--cp-space-md);">
    <span class="label label-row">What it sends</span>
    <ul class="measure-list" id="measures">
      <li class="measure-choice"><span class="measure-text"><strong>Heart rate</strong><small>About once a second</small></span><span class="measure-value">139 bpm</span><span class="measure-use">Use this device<span class="switch" role="switch" aria-checked="true" aria-label="Use this device for heart rate"></span></span></li>
      <li class="measure-choice"><span class="measure-text"><strong>Steps</strong><small>Synced 4 minutes ago</small></span><span class="measure-value">4 812</span><span class="measure-use"><span class="measure-used">Used</span></span></li>
      <li><span class="measure-text"><strong>Battery</strong><small>Read when connected</small></span><span class="measure-value">82%</span></li>
    </ul>
    <button type="button" class="text-button">Change which device is used</button>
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
`})))()}var s;function c(){return(c=e((()=>{s=`<main class="phone">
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
      <li class="measure-choice"><span class="measure-text"><strong>Heart rate</strong><small>Last reading 2 minutes ago</small></span><span class="measure-value">—</span><span class="measure-use">Use this device<span class="switch" role="switch" aria-checked="false" aria-label="Use this device for heart rate"></span></span></li>
      <li class="measure-choice"><span class="measure-text"><strong>Steps</strong><small>Synced 4 minutes ago</small></span><span class="measure-value">4 812</span><span class="measure-use"><span class="measure-used">Used</span></span></li>
      <li><span class="measure-text"><strong>Battery</strong><small>Read when connected</small></span><span class="measure-value">82%</span></li>
    </ul>
    <button type="button" class="text-button">Change which device is used</button>
    <div style="display: flex; gap: var(--cp-space-sm);">
      <MobileButton kind="secondary" size="md" class="text-button" style="border: 2px solid var(--cp-outline);">Disconnect</MobileButton>
      <button type="button" class="text-button text-button--danger">Forget this device</button>
    </div>
  </div>
</main>
`})))()}var l;function u(){return(u=e((()=>{l=`<main class="phone">
  <MobileTopBar title="Settings"><MobileIconButton icon="plus" :icon-size="22" filled aria-label="Add a device" /></MobileTopBar>
  <div class="view-tabs settings-tabs" role="tablist" aria-label="Settings sections" id="settings-tabs">
    <button type="button" role="tab" aria-selected="false">General</button>
    <button type="button" role="tab" aria-selected="true">Devices</button>
  </div>
  <div class="settings-body" style="padding-bottom: var(--cp-space-xl);">
    <MobileEmptyState id="no-devices" title="No devices yet">
      Add your treadmill, a foot pod or a heart rate band. Poulpy shows their numbers together while you run, and records the session. Switch the device on first.
      <template #action><MobileButton kind="secondary" size="sm" icon="plus">Add my first device</MobileButton></template>
    </MobileEmptyState>
  </div>
  <MobileNavBar active="you" />
</main>
`})))()}var d;function f(){return(f=e((()=>{d=`<main class="phone">

  <MobileTopBar title="Devices" leading="back" back-label="Back to settings"><MobileIconButton icon="plus" :icon-size="22" filled aria-label="Add a device" /></MobileTopBar>
  <div class="settings-body" style="padding-top: var(--cp-space-lg);">
    <span class="label label-row">Your devices</span>
    <button type="button" class="device-row" data-component="device-row"><span class="device-icon" aria-hidden="true"><MobileIcon name="gauge" /><span class="presence"></span></span><span class="device-text"><strong>Home treadmill</strong><span class="state">Connected</span><small>Speed, distance, incline, energy</small></span><span class="chevron-right"><MobileIcon name="chevron-right" :size="22" /></span></button>
    <button type="button" class="device-row" data-component="device-row"><span class="device-icon" aria-hidden="true"><MobileIcon name="footprints" /><span class="presence"></span></span><span class="device-text"><strong>Foot pod</strong><span class="state">Connected · battery 80%</span><small>Speed, distance, cadence</small></span><span class="chevron-right"><MobileIcon name="chevron-right" :size="22" /></span></button>
    <button type="button" class="device-row" data-component="device-row"><span class="device-icon" aria-hidden="true"><MobileIcon name="heart-pulse" /><span class="presence"></span></span><span class="device-text"><strong>Heart rate band</strong><span class="state">Connected · battery 60%</span><small>Heart rate</small></span><span class="chevron-right"><MobileIcon name="chevron-right" :size="22" /></span></button>
  </div>
</main>
`})))()}var p;function m(){return(m=e((()=>{p=`<main class="phone">
  <MobileTopBar title="Heart rate" leading="back" back-label="Back to data sources" />
  <p class="app-bar-sub">Tap a device to use it in Live</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md);">
    <div class="source-card" data-component="source-card" role="radiogroup" aria-label="Heart rate source">
      <div class="source-head"><strong>Source</strong><span class="live-tag">live</span></div>
      <button type="button" role="radio" aria-checked="true" class="source-row"><span class="source-text"><strong>Automatic</strong><small>Heart rate band</small></span><span class="source-value">142 bpm</span><MobileIcon name="check" :size="20" /></button>
      <button type="button" role="radio" aria-checked="false" class="source-row"><span class="source-text"><strong>Heart rate band</strong><small>Chest · 0.4 s ago</small></span><span class="source-value">142 bpm</span></button>
      <button type="button" role="radio" aria-checked="false" class="source-row"><span class="source-text"><strong>Fitbit Air</strong><small>Wrist · 1.1 s ago</small></span><span class="source-value">139 bpm</span></button>
      <button type="button" role="radio" aria-checked="false" class="source-row"><span class="source-text"><strong>Home treadmill</strong><small>Grips · 2.0 s ago</small></span><span class="source-value">150 bpm</span></button>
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
`})))()}var h;function g(){return(g=e((()=>{h=`<main class="phone">
  <MobileTopBar title="Speed and distance" leading="back" back-label="Back to data sources" />
  <p class="app-bar-sub">Tap a device to use it in Live</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md);">
    <div class="source-card" data-component="source-card">
      <div class="source-head"><strong>Source</strong><span class="live-tag">live</span></div>
      <div role="radiogroup" aria-label="Speed source">
        <button type="button" role="radio" aria-checked="true" class="source-row"><span class="source-text"><strong>Automatic</strong><small>Foot pod</small></span><span class="source-value">9.8 km/h</span><MobileIcon name="check" :size="20" /></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="source-text"><strong>Foot pod</strong><small>Measured · 0.4 s ago</small></span><span class="source-value">9.8 km/h</span></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="source-text"><strong>Home treadmill</strong><small>Measured · 1.0 s ago</small></span><span class="source-value">10.0 km/h</span></button>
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
`})))()}var _;function v(){return(v=e((()=>{_=`<main class="phone">
  <MobileTopBar title="Steps" leading="back" back-label="Back to data sources" />
  <p class="app-bar-sub">Measured, synced or calculated</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md);">
    <div class="source-card" data-component="source-card">
      <div class="source-head"><strong>Source</strong><span class="live-tag">live</span></div>
      <div role="radiogroup" aria-label="Steps source">
        <button type="button" role="radio" aria-checked="true" class="source-row"><span class="source-text"><strong>Automatic</strong><small>Phone pedometer</small></span><span class="source-value">4 802</span><MobileIcon name="check" :size="20" /></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="source-text"><strong>Phone pedometer</strong><small>Measured · live · only while you carry the phone</small></span><span class="source-value">4 802</span></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="source-text"><strong>Estimate from cadence</strong><small>Calculated · live · from the foot pod</small></span><span class="source-value">≈ 4 790</span></button>
        <button type="button" role="radio" aria-checked="false" class="source-row"><span class="source-text"><strong>Fitbit Air</strong><small>Measured · synced 4 min ago</small></span><span class="source-value">4 812</span></button>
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
`})))()}var y,b,x,S,C,w,T,E,D,O;function k(){return(k=e((()=>{t(),i(),o(),c(),u(),f(),m(),g(),v(),y={title:`Mobile/Screens/You/Devices and live data`,tags:[`!autodocs`,`agreed`],parameters:{layout:`fullscreen`,mockup:{},docs:{canvas:{sourceState:`none`}}}},b={name:`Live data · heart rate`,...n(p)},x={name:`Live data · speed and distance`,...n(h)},S={name:`Live data · steps`,...n(_)},C={name:`Device page · sending`,...n(a)},w={name:`Device page · not sharing`,...n(s)},T={name:`Add a device`,...n(r),parameters:{a11y:{test:`todo`},mockup:{issue:104}}},E={name:`No devices yet`,...n(l),parameters:{mockup:{issue:104}}},D={name:`Devices`,...n(d),parameters:{a11y:{test:`todo`},mockup:{issue:void 0}}},O=[`LiveDataHeartRate`,`LiveDataSpeed`,`LiveDataSteps`,`DevicePageLive`,`DevicePageSilent`,`DeviceAdd`,`DevicesEmpty`,`DevicesList`],b.parameters={...b.parameters,docs:{...b.parameters?.docs,source:{originalSource:`{
  name: "Live data · heart rate",
  ...screen(screenLiveDataHeartRate)
}`,...b.parameters?.docs?.source},description:{story:`Settings · live data · heart rate: pick the source and compare the devices over the last minute.`,...b.parameters?.docs?.description}}},x.parameters={...x.parameters,docs:{...x.parameters?.docs,source:{originalSource:`{
  name: "Live data · speed and distance",
  ...screen(screenLiveDataSpeed)
}`,...x.parameters?.docs?.source},description:{story:`Settings · live data · speed and distance: pick the source and compare the devices over the last minute.`,...x.parameters?.docs?.description}}},S.parameters={...S.parameters,docs:{...S.parameters?.docs,source:{originalSource:`{
  name: "Live data · steps",
  ...screen(screenLiveDataSteps)
}`,...S.parameters?.docs?.source},description:{story:`Settings · live data · steps: measured, synced and calculated sources, and the stride length of the estimate.`,...S.parameters?.docs?.description}}},C.parameters={...C.parameters,docs:{...C.parameters?.docs,source:{originalSource:`{
  name: "Device page · sending",
  ...screen(screenDevicePageLive)
}`,...C.parameters?.docs?.source},description:{story:`Settings · device page: what the device sends and how steady its signal is.`,...C.parameters?.docs?.description}}},w.parameters={...w.parameters,docs:{...w.parameters?.docs,source:{originalSource:`{
  name: "Device page · not sharing",
  ...screen(screenDevicePageSilent)
}`,...w.parameters?.docs?.source},description:{story:`Settings · device page: the band is connected but not sharing heart rate.`,...w.parameters?.docs?.description}}},T.parameters={...T.parameters,docs:{...T.parameters?.docs,source:{originalSource:`{
  name: "Add a device",
  ...screen(screenDeviceAdd),
  parameters: {
    a11y: {
      test: 'todo'
    },
    mockup: {
      issue: 104
    }
  }
}`,...T.parameters?.docs?.source},description:{story:`Settings · add a device.`,...T.parameters?.docs?.description}}},E.parameters={...E.parameters,docs:{...E.parameters?.docs,source:{originalSource:`{
  name: "No devices yet",
  ...screen(screenDevicesEmpty),
  parameters: {
    mockup: {
      issue: 104
    }
  }
}`,...E.parameters?.docs?.source},description:{story:`Settings · no devices yet.`,...E.parameters?.docs?.description}}},D.parameters={...D.parameters,docs:{...D.parameters?.docs,source:{originalSource:`{
  name: "Devices",
  ...screen(screenDevicesList),
  parameters: {
    a11y: {
      test: 'todo'
    },
    mockup: {
      issue: undefined
    }
  }
}`,...D.parameters?.docs?.source},description:{story:`Settings · devices.`,...D.parameters?.docs?.description}}}})))()}k();export{T as DeviceAdd,C as DevicePageLive,w as DevicePageSilent,E as DevicesEmpty,D as DevicesList,b as LiveDataHeartRate,x as LiveDataSpeed,S as LiveDataSteps,O as __namedExportsOrder,y as default};