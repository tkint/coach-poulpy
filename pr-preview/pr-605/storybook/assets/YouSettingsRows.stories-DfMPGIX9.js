import{n as e}from"./rolldown-runtime-sJBDdmOt.js";import{n as t,r as n}from"./screen-FqAHk_PP.js";var r;function i(){return(i=e((()=>{r=`<main class="phone">
  <MobileTopBar title="Settings" leading="back" />
  <div class="form-body" style="padding-top: var(--cp-space-lg);">
    <span class="label label-row">Appearance</span>
    <div class="settings-list" id="appearance">
      <MobileSettingsRow id="theme" icon="sun-moon" title="Theme" detail="System" />
    </div>
    <span class="field-note">System follows your phone’s light or dark mode.</span>
    <span class="label label-row" style="margin-top: var(--cp-space-sm);">Region</span>
    <div class="settings-list" id="region">
      <MobileSettingsRow id="language" icon="languages" title="Language" detail="System" />
      <MobileSettingsRow id="units" icon="ruler" title="Units" detail="Metric · km, km/h, kg, cm" />
    </div>
    <span class="field-note">Imperial uses mi, mph, lb, ft and in. Weight and height you logged are converted, never changed.</span>
    <span class="label label-row" style="margin-top: var(--cp-space-sm);">App</span>
    <div class="settings-list" id="app">
      <MobileSettingsRow icon="gauge" title="Devices" detail="3 connected · treadmill, foot pod, heart rate band" />
      <MobileSettingsRow id="app-icon" picture="../../../poulpy/mood_happy.svg" title="App icon" detail="Happy · default" />
    </div>
    <span class="label label-row" style="margin-top: var(--cp-space-sm);">About</span>
    <div class="settings-list" id="about">
      <MobileSettingsRow icon="info" title="About Coach Poulpy" detail="Version 0.1 · data stays on this phone" />
    </div>
  </div>
</main>
`})))()}var a,o,s;function c(){return(c=e((()=>{t(),i(),a={title:`Mobile/Screens/You/Settings (one row style)`,tags:[`!autodocs`,`draft`],parameters:{layout:`fullscreen`,mockup:{},docs:{canvas:{sourceState:`none`}}}},o={name:`Settings`,...n(r)},s=[`Settings`],o.parameters={...o.parameters,docs:{...o.parameters?.docs,source:{originalSource:`{
  name: 'Settings',
  ...screen(screenSettingsRows)
}`,...o.parameters?.docs?.source},description:{story:`Settings · Theme, Language and Units join Devices, App icon and About in the same icon, title and detail row.`,...o.parameters?.docs?.description}}}})))()}c();export{o as Settings,s as __namedExportsOrder,a as default};