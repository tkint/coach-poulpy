import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenSteps7 from './you-weekly-graphs-steps-7-days.html?raw'
import screenSteps30 from './you-weekly-graphs-steps-30-days.html?raw'
import screenStepsYear from './you-weekly-graphs-steps-year.html?raw'
import screenStepsAllTime from './you-weekly-graphs-steps-all-time.html?raw'
import screenStepsNone from './you-weekly-graphs-steps-none.html?raw'
import screenEditSteps from './you-edit-statistics-steps.html?raw'

// The steps chart is a third card in Weekly graphs, after Distance, built like the other two: its own scale, a bar per period.
const meta = {
  title: 'Mobile/Screens/You/Steps graph',
  tags: ['!autodocs', 'agreed'],
  parameters: { layout: 'fullscreen', mockup: { issue: 595 }, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** You · Weekly graphs, 7 days: a Steps per day card after Distance, a bar per day. */
export const Steps7days: Story = { name: 'Steps graph, 7 days', ...screen(screenSteps7) }
/** You · Weekly graphs, 30 days: a bar per day, labelled every 7th day, today in the strong colour. */
export const Steps30days: Story = { name: 'Steps graph, 30 days', ...screen(screenSteps30) }
/** You · Weekly graphs, Year: steps per month. */
export const StepsYear: Story = { name: 'Steps graph, Year', ...screen(screenStepsYear) }
/** You · Weekly graphs, All time: steps per year. */
export const StepsAllTime: Story = { name: 'Steps graph, All time', ...screen(screenStepsAllTime) }
/** You · Weekly graphs, no steps in the period (no pedometer or band steps): the card says so instead of drawing empty bars, like Distance. */
export const StepsNone: Story = { name: 'Steps graph, no steps', ...screen(screenStepsNone) }
/** Edit statistics · a Steps graph switch and handle, after Distance graph. */
export const StepsEditStatistics: Story = { name: 'Edit statistics, Steps graph', ...screen(screenEditSteps) }
