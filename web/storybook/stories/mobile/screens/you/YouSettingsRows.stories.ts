import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenSettingsRows from './settings-rows.html?raw'

// Settings with one row style: every menu is an icon, a title, one line of detail and a chevron, grouped in one card per section.
const meta = {
  title: 'Mobile/Screens/You/Settings (one row style)',
  tags: ['!autodocs', 'draft'],
  parameters: { layout: 'fullscreen', mockup: {}, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** Settings · Theme, Language and Units join Devices, App icon and About in the same icon, title and detail row. */
export const Settings: Story = { name: 'Settings', ...screen(screenSettingsRows) }
