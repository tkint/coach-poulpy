import{n as e}from"./rolldown-runtime-sJBDdmOt.js";import{n as t,r as n}from"./screen-CzYfYuSw.js";import{i as r,r as i}from"./play-DEOdxaun.js";var a;function o(){return(o=e((()=>{a=`<main class="phone">

  <MobileTopBar title="Health Connect" leading="back" back-label="Back to devices" />
  <p class="app-bar-sub">{{ state === 'off' ? 'Reading only' : 'Connected' }}</p>
  <div class="settings-body" style="padding-top: var(--cp-space-md); gap: var(--cp-space-md);">
    <section v-if="state === 'refused'" class="error-card" id="refused" data-component="error-card" role="alert">
      <MobileIcon name="circle-exclamation-point" :size="20" />
      <div class="error-text"><strong>Health Connect said no</strong><span>Coach Poulpy can't write your sessions there until you allow it. Nothing is sent meanwhile.</span>
        <div class="error-actions"><button type="button" class="pill-button">Open Health Connect</button></div></div>
    </section>
    <span class="label label-row">Your sessions</span>
    <div class="switch-row" id="write-sessions" data-component="switch-row">
      <span><strong>Save sessions to Health Connect</strong><small>Each finished session, with its type, start, end, energy and heart rate when known.</small></span>
      <span class="switch" role="switch" :aria-checked="state === 'on' ? 'true' : 'false'" aria-label="Save sessions to Health Connect" @click="state = state === 'on' ? 'off' : 'on'"></span>
    </div>
    <p class="hint" v-if="state === 'on'">Sessions you delete here are removed there too.</p>
    <span class="label label-row">What Coach Poulpy reads</span>
    <ul class="measure-list" id="reads">
      <li><span class="measure-text"><strong>Steps, energy, distance</strong><small>For the whole day, from all your apps</small></span></li>
      <li><span class="measure-text"><strong>Resting heart rate</strong><small>The latest one</small></span></li>
    </ul>
    <button type="button" class="text-button">Manage in Health Connect</button>
  </div>
</main>
`})))()}var s,c,l,u,d,f,p,m;function h(){return(h=e((()=>{t(),r(),o(),{expect:s,userEvent:c,waitFor:l}=__STORYBOOK_MODULE_TEST__,u={title:`Mobile/Screens/You/Health Connect`,tags:[`!autodocs`,`draft`],parameters:{layout:`fullscreen`,mockup:{issue:23},docs:{canvas:{sourceState:`none`}}}},d={name:`Switch off`,...n(a,{state:`off`}),play:async({canvasElement:e})=>{let t=()=>i(e,`#write-sessions [role=switch]`).getAttribute(`aria-checked`);await s(t()).toBe(`false`),await c.click(i(e,`#write-sessions [role=switch]`)),await l(()=>s(t()).toBe(`true`)),await c.click(i(e,`#write-sessions [role=switch]`)),await l(()=>s(t()).toBe(`false`))}},f={name:`Switch on`,...n(a,{state:`on`})},p={name:`Permission refused`,...n(a,{state:`refused`})},m=[`SwitchOff`,`SwitchOn`,`PermissionRefused`],d.parameters={...d.parameters,docs:{...d.parameters?.docs,source:{originalSource:`{
  name: "Switch off",
  ...screen(screenHealthConnect, {
    state: 'off'
  }),
  play: async ({
    canvasElement
  }) => {
    const aria = () => find(canvasElement, '#write-sessions [role=switch]')!.getAttribute('aria-checked');
    await expect(aria()).toBe('false');
    await userEvent.click(find(canvasElement, '#write-sessions [role=switch]')!);
    await waitFor(() => expect(aria()).toBe('true'));
    await userEvent.click(find(canvasElement, '#write-sessions [role=switch]')!);
    await waitFor(() => expect(aria()).toBe('false'));
  }
}`,...d.parameters?.docs?.source},description:{story:`Health Connect, switch off: the default. Turning it on asks Health Connect for permission to write workouts.`,...d.parameters?.docs?.description}}},f.parameters={...f.parameters,docs:{...f.parameters?.docs,source:{originalSource:`{
  name: "Switch on",
  ...screen(screenHealthConnect, {
    state: 'on'
  })
}`,...f.parameters?.docs?.source},description:{story:`Health Connect, switch on: each finished session is saved once; deleting one in the app removes it there.`,...f.parameters?.docs?.description}}},p.parameters={...p.parameters,docs:{...p.parameters?.docs,source:{originalSource:`{
  name: "Permission refused",
  ...screen(screenHealthConnect, {
    state: 'refused'
  })
}`,...p.parameters?.docs?.source},description:{story:`Health Connect, permission refused: the switch stays off and a crimson card explains, with a way to Health Connect's settings.`,...p.parameters?.docs?.description}}}})))()}h();export{p as PermissionRefused,d as SwitchOff,f as SwitchOn,m as __namedExportsOrder,u as default};