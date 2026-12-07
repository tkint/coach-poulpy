import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { screen } from '../screen'
import screenYouToday from './you-today.html?raw'
import screenYouTodayActivityOff from './you-today-activity-off.html?raw'
import screenDevicesDataSources from './devices-data-sources.html?raw'
import screenDataSources from './data-sources.html?raw'
import screenStepsToday from './steps-today.html?raw'

// Today's live numbers on You, and where each reading comes from (#585). Numbers that only mean something during a
// session (speed, pace, distance, cadence, incline) stay on Live. Once agreed, this replaces "Live data as the main
// screen": Settings › Devices opens the devices list again, and its Data sources row opens the source picker.
const meta = {
  title: "Mobile/Screens/You/Today and data sources",
  tags: ['!autodocs', 'draft'],
  parameters: { layout: 'fullscreen', mockup: { issue: 585 }, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** You · Today: a glance card per reading (heart rate now and at rest, steps against the usual, energy, distance). Each opens its own page. */
export const YouToday: Story = {
  name: "You · Today",
  ...screen(screenYouToday),
}
/** You · Today before connecting a health app: a slim row offers to connect Health Connect (Apple Health on iPhone) for the whole day; closing it keeps the phone only. */
export const YouTodayActivityOff: Story = {
  name: "You · Today, not connected",
  ...screen(screenYouTodayActivityOff),
}
/** Steps, opened from its card: today against the usual, distance and energy, steps per hour, and the source, which opens Data sources. Heart rate, Energy and Distance pages follow the same layout. */
export const StepsToday: Story = {
  name: "Steps · today",
  ...screen(screenStepsToday),
}
/** Settings › Devices: the devices list, with Health Connect under Health apps and a Data sources row. */
export const DevicesDataSources: Story = {
  name: "Devices · Data sources row",
  ...screen(screenDevicesDataSources),
  // CLEANUP: the devices list's green "Connected" line fails contrast, as on the agreed "Devices" story; fix both together, then drop the todo.
  parameters: { a11y: { test: 'todo' } },
}
/** Data sources: every reading and the devices that send it, one picked. A chevron opens the comparison over the last minute. */
export const DataSources: Story = {
  name: "Data sources",
  ...screen(screenDataSources),
}
