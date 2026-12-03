import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenYouGuest from './you-guest.html?raw'
import screenYouPending from './you-pending.html?raw'
import screenYouSignedIn from './you-signed-in.html?raw'
import screenYouWeeklyGraphs from './you-weekly-graphs.html?raw'
import screenYouEditWeekly from './you-edit-statistics-weekly-graphs.html?raw'
import screenWG7days from './you-weekly-graphs-7-days.html?raw'
import screenWGYear from './you-weekly-graphs-year.html?raw'
import screenWGAllTime from './you-weekly-graphs-all-time.html?raw'
import screenWGEmpty from './you-weekly-graphs-empty.html?raw'
import screenWGOneChart from './you-weekly-graphs-one-chart.html?raw'
import screenWGSteps from './you-weekly-graphs-steps.html?raw'
import screenWGMore from './you-weekly-graphs-more.html?raw'
import screenWGSpeed from './you-weekly-graphs-speed.html?raw'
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
/** You · signed in. */
export const YouSignedIn: Story = { name: 'You, signed in', ...screen(screenYouSignedIn) }
/** You · Weekly graphs, 30 days: active minutes and distance for the last 5 weeks, the current week in the strong colour. Draft for #552. */
export const YouWeeklyGraphs: Story = {
  name: 'Weekly graphs, 30 days',
  tags: ['!autodocs', 'draft'],
  ...screen(screenYouWeeklyGraphs),
  parameters: { mockup: { issue: 552 } },
}
/** Edit statistics · a switch and a handle per block, to choose and order what You shows. */
export const YouEditStatistics: Story = { name: 'Edit statistics', ...screen(screenYouEditStatistics) }
/** You · Weekly graphs, daily bars. Draft for #552. */
export const YouWeeklyGraphs7days: Story = {
  name: 'Weekly graphs, 7 days',
  tags: ['!autodocs', 'draft'],
  ...screen(screenWG7days),
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, monthly bars. Draft for #552. */
export const YouWeeklyGraphsYear: Story = {
  name: 'Weekly graphs, Year',
  tags: ['!autodocs', 'draft'],
  ...screen(screenWGYear),
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, yearly bars. Draft for #552. */
export const YouWeeklyGraphsAllTime: Story = {
  name: 'Weekly graphs, All time',
  tags: ['!autodocs', 'draft'],
  ...screen(screenWGAllTime),
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, no session yet. Draft for #552. */
export const YouWeeklyGraphsEmpty: Story = {
  name: 'Weekly graphs, Empty',
  tags: ['!autodocs', 'draft'],
  ...screen(screenWGEmpty),
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, alternative: one chart with a Minutes / Distance / Sessions switch. Draft for #552. */
export const YouWeeklyGraphsOneChart: Story = {
  name: 'Weekly graphs, One chart, metric switch',
  tags: ['!autodocs', 'draft'],
  ...screen(screenWGOneChart),
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, option: steps per week and per active day, counted from treadmill cadence. Draft for #552. */
export const YouWeeklyGraphsSteps: Story = {
  name: 'Weekly graphs, Steps',
  tags: ['!autodocs', 'draft'],
  ...screen(screenWGSteps),
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, option: sessions per week, weight lifted per week and time of day. Draft for #552. */
export const YouWeeklyGraphsMore: Story = {
  name: 'Weekly graphs, More charts',
  tags: ['!autodocs', 'draft'],
  ...screen(screenWGMore),
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, option: a line chart of average treadmill speed per week. Draft for #552. */
export const YouWeeklyGraphsSpeed: Story = {
  name: 'Weekly graphs, Average speed',
  tags: ['!autodocs', 'draft'],
  ...screen(screenWGSpeed),
  parameters: { mockup: { issue: 552 } },
}
/** You · Weekly graphs, the info button open: the notes about the charts (week range, data source) live here, not on the card. Draft for #552. */
export const YouWeeklyGraphsInfo: Story = {
  name: 'Weekly graphs, info open',
  tags: ['!autodocs', 'draft'],
  ...screen(screenWGInfo),
  parameters: { mockup: { issue: 552 } },
}
/** Edit statistics · with the Weekly graphs block, after Sessions and time. Draft for #552. */
export const YouEditWeeklyGraphs: Story = {
  name: 'Edit statistics, weekly graphs',
  tags: ['!autodocs', 'draft'],
  ...screen(screenYouEditWeekly),
  parameters: { mockup: { issue: 552 } },
}
