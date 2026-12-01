import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenLiveConnecting from './live-connecting.html?raw'
import screenLiveNoDevice from './live-no-device.html?raw'

// The Live screen while it looks for the added devices (#104): the numbers card stays as it is, and the bottom card goes from the loader to the error.
const meta = {
  title: "Mobile/Screens/Home/Live search",
  tags: ['!autodocs', 'agreed'],
  parameters: { layout: 'fullscreen', mockup: {}, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** Live · looking for the added devices. */
export const LiveConnecting: Story = {
  name: "Connecting",
  ...screen(screenLiveConnecting),
  parameters: { mockup: { issue: 104 } },
}
/** Live · no device found, the error in the loader's card. */
export const LiveNoDevice: Story = {
  name: "No device found",
  ...screen(screenLiveNoDevice),
  parameters: { mockup: { issue: 104 } },
}
