import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenLiveDataMain from './live-data-main.html?raw'
import screenLiveDataMainActivityOff from './live-data-main-activity-off.html?raw'

// Live data as the main screen behind the Settings row "Devices" (unchanged), with the devices list one tap away (#585).
// Replaces the Live data row of the devices list in "Devices and live data" once agreed.
const meta = {
  title: "Mobile/Screens/You/Live data as the main screen",
  tags: ['!autodocs', 'agreed'],
  parameters: { layout: 'fullscreen', mockup: { issue: 585 }, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** Settings › Live data: every number and its sources. The Devices button in the bar opens the list of added devices. Phone activity is allowed, so the phone pedometer is one of the steps sources. */
export const LiveDataMain: Story = {
  name: "Live data · main screen",
  ...screen(screenLiveDataMain),
}
/** Phone activity is not allowed: a card at the top offers to allow it, and the phone pedometer is not a steps source yet. */
export const LiveDataMainActivityOff: Story = {
  name: "Live data · phone activity off",
  ...screen(screenLiveDataMainActivityOff),
}
