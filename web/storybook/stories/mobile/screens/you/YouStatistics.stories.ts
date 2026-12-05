import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenYouGuest from './you-guest.html?raw'
import screenYouPending from './you-pending.html?raw'
import screenYouSignedIn from './you-signed-in.html?raw'
import screenWG7days from './you-weekly-graphs-7-days.html?raw'
import screenWGYear from './you-weekly-graphs-year.html?raw'
import screenWGAllTime from './you-weekly-graphs-all-time.html?raw'
import screenWGEmpty from './you-weekly-graphs-empty.html?raw'
import screenWGNoDistance from './you-weekly-graphs-no-distance.html?raw'
import screenWGInfo from './you-weekly-graphs-info.html?raw'
import screenYouEditStatistics from './you-edit-statistics.html?raw'

// You is one scrolling page: the profile card with its badge, then Statistics. The cog opens Settings.
const meta = {
  title: 'Mobile/Screens/You/Statistics',
  tags: ['!autodocs', 'agreed'],
  parameters: { layout: 'fullscreen', mockup: {}, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** You · a guest: the profile card carries the Guest badge; Statistics follow it, with a period switch (7 days, 30 days, Year, All time) and an Edit button; the cog opens Settings. */
export const YouGuest: Story = { name: 'You, guest', ...screen(screenYouGuest) }
/** You · account created, email not confirmed yet. */
export const YouPending: Story = { name: 'You, confirm your email', ...screen(screenYouPending) }
/** You · signed in, with Weekly graphs for 30 days: time and distance for the last 30 days, a bar per day, labelled every 7th day, today in the strong colour; the info button at the card's top right holds the notes. */
export const YouSignedIn: Story = { name: 'You, signed in', ...screen(screenYouSignedIn) }
/** You · Weekly graphs, 7 days: one card per chart, each with its own scale; a bar per day. */
export const YouWeeklyGraphs7days: Story = {
  name: 'Weekly graphs, 7 days',
  ...screen(screenWG7days),
  tags: ['!autodocs', 'agreed'],
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, Year: monthly bars. */
export const YouWeeklyGraphsYear: Story = {
  name: 'Weekly graphs, Year',
  ...screen(screenWGYear),
  tags: ['!autodocs', 'agreed'],
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, All time: yearly bars. */
export const YouWeeklyGraphsAllTime: Story = {
  name: 'Weekly graphs, All time',
  ...screen(screenWGAllTime),
  tags: ['!autodocs', 'agreed'],
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, no session yet. */
export const YouWeeklyGraphsEmpty: Story = {
  name: 'Weekly graphs, Empty',
  ...screen(screenWGEmpty),
  tags: ['!autodocs', 'agreed'],
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, 30 days with no distance: the distance card says so instead of drawing empty bars. */
export const YouWeeklyGraphsNoDistance: Story = {
  name: 'Weekly graphs, no distance',
  ...screen(screenWGNoDistance),
  tags: ['!autodocs', 'agreed'],
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, the info button open: the notes about the charts (day range, data source) live here, not on the card. */
export const YouWeeklyGraphsInfo: Story = {
  name: 'Weekly graphs, info open',
  ...screen(screenWGInfo),
  tags: ['!autodocs', 'agreed'],
  parameters: { mockup: { issue: 552 } },
}
/** Edit statistics · a switch and a handle per block, to choose and order what You shows; Weekly graphs sits after Sessions and time. */
export const YouEditStatistics: Story = { name: 'Edit statistics', ...screen(screenYouEditStatistics) }
