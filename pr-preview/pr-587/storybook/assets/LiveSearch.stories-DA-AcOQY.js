import{n as e}from"./rolldown-runtime-sJBDdmOt.js";import{n as t,r as n}from"./screen-B6OttvO7.js";var r;function i(){return(i=e((()=>{r=`<main class="phone">
  <MobileTopBar title="Live" leading="back"><button type="button" class="device-pill device-pill--none" id="devices-pill"><span class="dot" aria-hidden="true"></span>None connected</button></MobileTopBar>
  <div class="live-body">
      <section class="live-numbers" id="live-numbers" aria-label="Live numbers" data-component="live-numbers">
        <div class="grid">
        <div class="live-tile"><span class="label">Speed</span><span class="big">–</span><span class="unit">km/h</span></div>
        <div class="live-tile"><span class="label">Pace</span><span class="big">–:––</span><span class="unit">/km</span></div>
        </div>
        <div class="grid">
          <div class="live-tile live-tile--small"><span class="label">Distance</span><span class="value">– <small>km</small></span></div>
          <div class="live-tile live-tile--small"><span class="label">Steps (estimated)</span><span class="value">–</span></div>
        </div>
      </section>
      <section class="recorder recorder--notice recorder--bottom" id="connecting" aria-label="Connecting" data-component="recorder">
        <MobilePoulpyLoader :size="48" label="Connecting to Test treadmill" />
        <strong>Connecting to Test treadmill…</strong>
      </section>
  </div>
</main>
`})))()}var a;function o(){return(o=e((()=>{a=`<main class="phone">
  <MobileTopBar title="Live" leading="back"><button type="button" class="device-pill device-pill--none" id="devices-pill"><span class="dot" aria-hidden="true"></span>None connected</button></MobileTopBar>
  <div class="live-body">
      <section class="live-numbers" id="live-numbers" aria-label="Live numbers" data-component="live-numbers">
        <div class="grid">
        <div class="live-tile"><span class="label">Speed</span><span class="big">–</span><span class="unit">km/h</span></div>
        <div class="live-tile"><span class="label">Pace</span><span class="big">–:––</span><span class="unit">/km</span></div>
        </div>
        <div class="grid">
          <div class="live-tile live-tile--small"><span class="label">Distance</span><span class="value">– <small>km</small></span></div>
          <div class="live-tile live-tile--small"><span class="label">Steps (estimated)</span><span class="value">–</span></div>
        </div>
      </section>
      <section class="recorder recorder--notice recorder--bottom" id="no-device" aria-label="No device connected" data-component="recorder">
        <MobileIcon name="circle-exclamation-point" :size="48" class="notice-error" />
        <strong>No device connected</strong>
        <p>Switch on your treadmill, pod or band. Poulpy connects to the ones you added as soon as they are nearby.</p>
        <MobileButton size="md">Manage devices</MobileButton>
      </section>
  </div>
</main>
`})))()}var s,c,l,u;function d(){return(d=e((()=>{t(),i(),o(),s={title:`Mobile/Screens/Home/Live search`,tags:[`!autodocs`,`agreed`],parameters:{layout:`fullscreen`,mockup:{},docs:{canvas:{sourceState:`none`}}}},c={name:`Connecting`,...n(r),parameters:{mockup:{issue:104}}},l={name:`No device found`,...n(a),parameters:{mockup:{issue:104}}},u=[`LiveConnecting`,`LiveNoDevice`],c.parameters={...c.parameters,docs:{...c.parameters?.docs,source:{originalSource:`{
  name: "Connecting",
  ...screen(screenLiveConnecting),
  parameters: {
    mockup: {
      issue: 104
    }
  }
}`,...c.parameters?.docs?.source},description:{story:`Live · looking for the added devices.`,...c.parameters?.docs?.description}}},l.parameters={...l.parameters,docs:{...l.parameters?.docs,source:{originalSource:`{
  name: "No device found",
  ...screen(screenLiveNoDevice),
  parameters: {
    mockup: {
      issue: 104
    }
  }
}`,...l.parameters?.docs?.source},description:{story:`Live · no device found, the error in the loader's card.`,...l.parameters?.docs?.description}}}})))()}d();export{c as LiveConnecting,l as LiveNoDevice,u as __namedExportsOrder,s as default};