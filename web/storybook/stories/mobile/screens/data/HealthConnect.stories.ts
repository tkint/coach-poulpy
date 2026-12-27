import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { expect, userEvent, waitFor } from 'storybook/test'
import { screen } from '../screen'
import { find } from '../play'
import screenHealthConnect from './health-connect.html?raw'

// Settings › Devices › Health Connect (#23): the page the Health Connect row opens. A switch, off by default, saves
// each finished session there; refusing the system permission turns it back off and says why. One page, three states (ADR 0036).
// Apple Health gets the same page on iPhone once it has its own issue.
const meta = {
  title: "Mobile/Screens/You/Health Connect",
  tags: ['!autodocs', 'draft'],
  parameters: { layout: 'fullscreen', mockup: { issue: 23 }, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** Health Connect, switch off: the default. Turning it on asks Health Connect for permission to write workouts. */
export const SwitchOff: Story = {
  name: "Switch off",
  ...screen(screenHealthConnect, { state: 'off' }),
  play: async ({ canvasElement }) => {
    const aria = () => find(canvasElement, '#write-sessions [role=switch]')!.getAttribute('aria-checked')
    await expect(aria()).toBe('false')
    await userEvent.click(find(canvasElement, '#write-sessions [role=switch]')!)
    await waitFor(() => expect(aria()).toBe('true'))
    await userEvent.click(find(canvasElement, '#write-sessions [role=switch]')!)
    await waitFor(() => expect(aria()).toBe('false'))
  },
}
/** Health Connect, switch on: each finished session is saved once; deleting one in the app removes it there. */
export const SwitchOn: Story = {
  name: "Switch on",
  ...screen(screenHealthConnect, { state: 'on' }),
}
/** Health Connect, permission refused: the switch stays off and a crimson card explains, with a way to Health Connect's settings. */
export const PermissionRefused: Story = {
  name: "Permission refused",
  ...screen(screenHealthConnect, { state: 'refused' }),
}
