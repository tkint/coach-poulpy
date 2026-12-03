import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenDevicePageLive from './device-page-live.html?raw'
import screenDevicePageSilent from './device-page-silent.html?raw'
import screenLiveData from './live-data.html?raw'
import screenLiveDataHeartRate from './live-data-heart-rate.html?raw'
import screenLiveDataSpeed from './live-data-speed.html?raw'
import screenLiveDataSteps from './live-data-steps.html?raw'

// The live data board and the redesigned device page (draft, ADR 0029): one card per number with every device that sends it,
// and a device page that shows only what that device sends. Nothing is built from these until a PR tags them `agreed`.
const meta = {
  title: "Mobile/Screens/You/Live data and device page",
  tags: ['!autodocs', 'draft'],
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
