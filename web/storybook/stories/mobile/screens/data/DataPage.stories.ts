import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenDataMain from './data-main.html?raw'
import screenDataActivityOff from './data-activity-off.html?raw'
import screenYouDataRow from './you-data-row.html?raw'

// The Data page, opened from You (#585): every live number with the device it comes from, whether Live records or not.
// Settings › Devices opens the list of devices again. Once agreed, this replaces "Live data as the main screen",
// the details screens go back to Data, and the Data row joins You.
const meta = {
  title: "Mobile/Screens/You/Data",
  tags: ['!autodocs', 'draft'],
  parameters: { layout: 'fullscreen', mockup: { issue: 585 }, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** You · the Data row, under the profile card, opens the Data page. */
export const YouDataRow: Story = {
  name: "You · Data row",
  ...screen(screenYouDataRow),
}
/** Data: one tile per value (speed, pace and distance apart), its latest value and the device it comes from. A tile with several sources opens its details, where the source is picked. Manage devices opens the list of devices. */
export const DataMain: Story = {
  name: "Data",
  ...screen(screenDataMain),
}
/** Data with phone activity not allowed: a card offers to allow it, and steps come from the cadence estimate. */
export const DataActivityOff: Story = {
  name: "Data · phone activity off",
  ...screen(screenDataActivityOff),
}
