import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenLiveDataMain from './live-data-main.html?raw'
import screenLiveDataMainActivityOff from './live-data-main-activity-off.html?raw'
import screenSettingsLiveDataRow from './settings-live-data-row.html?raw'

// Live data as the main screen of Settings, with the devices list one tap away (#585). Replaces the Devices row of
// Settings and the Live data row of the devices list in "Devices and live data" once agreed.
const meta = {
  title: "Mobile/Screens/You/Live data as the main screen",
  tags: ['!autodocs', 'draft'],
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
/** Settings: the Devices row becomes Live data, the page above. The devices list is reached from its bar. */
export const SettingsLiveDataRow: Story = {
  name: "Settings · Live data row",
  ...screen(screenSettingsLiveDataRow),
}
