import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenSettings from './settings.html?raw'
import screenSettingsAppIconSheet from './settings-app-icon-sheet.html?raw'

// Settings, behind the cog on You: Appearance, Region (language and units), App (devices and app icon) and About, every menu its own card.
const meta = {
  title: 'Mobile/Screens/You/Settings',
  tags: ['!autodocs', 'agreed'],
  parameters: { layout: 'fullscreen', mockup: {}, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** Settings · every menu is its own card with an icon, a title, one line of detail and a chevron, reached from the cog on You. */
export const Settings: Story = { name: 'Settings', ...screen(screenSettings) }
/** Settings · choose an app icon. */
export const SettingsAppIconSheet: Story = {
  name: "Choose an app icon",
  ...screen(screenSettingsAppIconSheet),
  parameters: { mockup: { issue: 177 } },
}
