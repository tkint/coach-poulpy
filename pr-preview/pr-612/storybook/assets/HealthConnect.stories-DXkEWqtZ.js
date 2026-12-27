import{n as e}from"./rolldown-runtime-sJBDdmOt.js";import{n as t,r as n}from"./screen-BEFfS4Xd.js";var r;function i(){return(i=e((()=>{r=`<main class="phone">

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
`})))()}var a,o,s,c,l,u;function d(){return(d=e((()=>{t(),i(),{expect:a}=__STORYBOOK_MODULE_TEST__,o={title:`Mobile/Screens/You/Health Connect`,tags:[`!autodocs`,`draft`],parameters:{layout:`fullscreen`,mockup:{issue:23},docs:{canvas:{sourceState:`none`}}}},s={name:`Switch off`,...n(r,{state:`off`}),play:async({canvasElement:e})=>{let t=e.querySelector(`div`).shadowRoot.querySelector(`#write-sessions [role=switch]`);await a(t.getAttribute(`aria-checked`)).toBe(`false`),t.click(),await a(t.getAttribute(`aria-checked`)).toBe(`true`)}},c={name:`Switch on`,...n(r,{state:`on`})},l={name:`Permission refused`,...n(r,{state:`refused`})},u=[`SwitchOff`,`SwitchOn`,`PermissionRefused`],s.parameters={...s.parameters,docs:{...s.parameters?.docs,source:{originalSource:`{
  name: "Switch off",
  ...screen(screenHealthConnect, {
    state: 'off'
  }),
  play: async ({
    canvasElement
  }) => {
    const root = canvasElement.querySelector('div')!.shadowRoot!;
    const sw = root.querySelector('#write-sessions [role=switch]') as HTMLElement;
    await expect(sw.getAttribute('aria-checked')).toBe('false');
    sw.click();
    await expect(sw.getAttribute('aria-checked')).toBe('true');
  }
}`,...s.parameters?.docs?.source},description:{story:`Health Connect, switch off: the default. Turning it on asks Health Connect for permission to write workouts.`,...s.parameters?.docs?.description}}},c.parameters={...c.parameters,docs:{...c.parameters?.docs,source:{originalSource:`{
  name: "Switch on",
  ...screen(screenHealthConnect, {
    state: 'on'
  })
}`,...c.parameters?.docs?.source},description:{story:`Health Connect, switch on: each finished session is saved once; deleting one in the app removes it there.`,...c.parameters?.docs?.description}}},l.parameters={...l.parameters,docs:{...l.parameters?.docs,source:{originalSource:`{
  name: "Permission refused",
  ...screen(screenHealthConnect, {
    state: 'refused'
  })
}`,...l.parameters?.docs?.source},description:{story:`Health Connect, permission refused: the switch stays off and a crimson card explains, with a way to Health Connect's settings.`,...l.parameters?.docs?.description}}}})))()}d();export{l as PermissionRefused,s as SwitchOff,c as SwitchOn,u as __namedExportsOrder,o as default};