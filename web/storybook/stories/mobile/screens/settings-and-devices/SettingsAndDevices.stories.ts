import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenDeviceAdd from './device-add.html?raw'
import screenDevicePageLive from './device-page-live.html?raw'
import screenDevicePageSilent from './device-page-silent.html?raw'
import screenDevicesEmpty from './devices-empty.html?raw'
import screenDevicesList from './devices-list.html?raw'
import screenLiveDataHeartRate from './live-data-heart-rate.html?raw'
import screenLiveDataSpeed from './live-data-speed.html?raw'
import screenLiveDataSteps from './live-data-steps.html?raw'
import screenLiveData from './live-data.html?raw'

// The Settings and devices screens of the apps (ADR 0029), drawn with the phone stylesheet (../screens.css).
// CLEANUP: the screens marked a11y todo carry axe findings the old mockups had (contrast of hints and past days, names of fields); fix them with the screens, then drop the todo.
const meta = {
  title: "Mobile/Screens/You/Devices and live data",
  tags: ['!autodocs', 'agreed'],
  parameters: { layout: 'fullscreen', mockup: {}, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** Settings · live data: one card per number, every device that sends it, one source picked. */
export const LiveData: Story = {
  name: "Live data",
  ...screen(screenLiveData),
}
/** Settings · live data · heart rate: pick the source and compare the devices over the last minute. */
export const LiveDataHeartRate: Story = {
  name: "Live data · heart rate",
  ...screen(screenLiveDataHeartRate),
}
/** Settings · live data · speed and distance: pick the source and compare the devices over the last minute. */
export const LiveDataSpeed: Story = {
  name: "Live data · speed and distance",
  ...screen(screenLiveDataSpeed),
}
/** Settings · live data · steps: measured, synced and calculated sources, and the stride length of the estimate. */
export const LiveDataSteps: Story = {
  name: "Live data · steps",
  ...screen(screenLiveDataSteps),
}
/** Settings · device page: what the device sends and how steady its signal is. */
export const DevicePageLive: Story = {
  name: "Device page · sending",
  ...screen(screenDevicePageLive),
}
/** Settings · device page: the band is connected but not sharing heart rate. */
export const DevicePageSilent: Story = {
  name: "Device page · not sharing",
  ...screen(screenDevicePageSilent),
}
/** Settings · add a device. */
export const DeviceAdd: Story = {
  name: "Add a device",
  ...screen(screenDeviceAdd),
  parameters: { a11y: { test: 'todo' }, mockup: { issue: 104 } },
}
/** Settings · no devices yet. */
export const DevicesEmpty: Story = {
  name: "No devices yet",
  ...screen(screenDevicesEmpty),
  parameters: { mockup: { issue: 104 } },
}
/** Settings · devices. */
export const DevicesList: Story = {
  name: "Devices",
  ...screen(screenDevicesList),
  parameters: { a11y: { test: 'todo' }, mockup: { issue: undefined } },
}
