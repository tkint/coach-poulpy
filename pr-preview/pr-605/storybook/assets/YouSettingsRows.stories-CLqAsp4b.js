import{n as e}from"./rolldown-runtime-sJBDdmOt.js";import{n as t,r as n}from"./screen-BuLU5v1m.js";var r;function i(){return(i=e((()=>{r=`<main class="phone">
  <MobileTopBar title="Settings" leading="back" />
  <div class="form-body" style="padding-top: var(--cp-space-lg);">
    <span class="label label-row">Appearance</span>
    <MobileSettingsRow card id="theme" icon="sun-moon" title="Theme" detail="System" />
    <span class="field-note">System follows your phone’s light or dark mode.</span>
    <span class="label label-row" style="margin-top: var(--cp-space-sm);">Region</span>
    <MobileSettingsRow card id="language" icon="languages" title="Language" detail="System" />
    <MobileSettingsRow card id="units" icon="ruler" title="Units" detail="Metric · km, km/h, kg, cm" />
    <span class="field-note">Imperial uses mi, mph, lb, ft and in. Weight and height you logged are converted, never changed.</span>
    <span class="label label-row" style="margin-top: var(--cp-space-sm);">App</span>
    <MobileSettingsRow card icon="gauge" title="Devices" detail="3 connected · treadmill, foot pod, heart rate band" />
    <MobileSettingsRow card id="app-icon" picture="../../../poulpy/mood_happy.svg" title="App icon" detail="Happy · default" />
    <span class="label label-row" style="margin-top: var(--cp-space-sm);">About</span>
    <MobileSettingsRow card icon="info" title="About Coach Poulpy" detail="Version 0.1 · data stays on this phone" />
  </div>
</main>
`})))()}var a,o,s;function c(){return(c=e((()=>{t(),i(),a={title:`Mobile/Screens/You/Settings (one row style)`,tags:[`!autodocs`,`draft`],parameters:{layout:`fullscreen`,mockup:{},docs:{canvas:{sourceState:`none`}}}},o={name:`Settings`,...n(r)},s=[`Settings`],o.parameters={...o.parameters,docs:{...o.parameters?.docs,source:{originalSource:`{
  name: 'Settings',
  ...screen(screenSettingsRows)
}`,...o.parameters?.docs?.source},description:{story:`Settings · Theme, Language and Units join Devices, App icon and About in the same icon, title and detail row.`,...o.parameters?.docs?.description}}}})))()}c();export{o as Settings,s as __namedExportsOrder,a as default};