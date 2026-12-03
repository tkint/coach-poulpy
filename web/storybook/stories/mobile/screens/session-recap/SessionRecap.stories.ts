import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { expect } from 'storybook/test'
import { screen } from '../screen'
import { expectClosed, expectOpen, find, press, pressScrim } from '../play'
import screenSessionRecapCircuit from './session-recap-circuit.html?raw'
import screenSessionRecapRun from './session-recap-run.html?raw'
import screenSessionRecapSets from './session-recap-sets.html?raw'
import screenSessionRecapSummaryOnly from './session-recap-summary-only.html?raw'
import screenSessionRecapFree from './session-recap-free.html?raw'
import screenSessionRecapFreeCreate from './session-recap-free-create.html?raw'

// The Session recap screens of the apps (ADR 0029), drawn with the phone stylesheet (../screens.css).
// The sets recap and the free walk each hold their states and overlays on one page (ADR 0036): a story only picks where the page starts.
const meta = {
  title: "Mobile/Screens/Home/Sessions/Session recap",
  tags: ['!autodocs', 'agreed'],
  parameters: { layout: 'fullscreen', mockup: {}, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** Session recap · circuit. */
export const SessionRecapCircuit: Story = {
  name: "Circuit",
  ...screen(screenSessionRecapCircuit),
  parameters: { mockup: { issue: 223 } },
}
/** Session recap · treadmill run. */
export const SessionRecapRun: Story = {
  name: "Treadmill run",
  ...screen(screenSessionRecapRun),
  parameters: { mockup: { issue: 223 } },
}
/** Session recap · sets, list open. */
export const SessionRecapSetsFull: Story = {
  name: "Sets, list open",
  ...screen(screenSessionRecapSets, { state: 'full' }),
  parameters: { mockup: { issue: 223 } },
  play: async ({ canvasElement }) => {
    await expectClosed(canvasElement, '#muscles-map')
    await press(canvasElement, 'Drag down to see the muscles')
    await expectOpen(canvasElement, '#muscles-map')
    await press(canvasElement, 'Drag up for the exercises')
    await expectClosed(canvasElement, '#muscles-map')
  },
}
/** Session recap · sets, share sheet. */
export const SessionRecapShare: Story = {
  name: "Share a session",
  ...screen(screenSessionRecapSets, { open: 'share' }),
  parameters: { mockup: { issue: 104 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '#share-sheet')
    await press(canvasElement, 'Close')
    await expectClosed(canvasElement, '#share-sheet')
    await press(canvasElement, 'Share this session')
    await expectOpen(canvasElement, '#share-sheet')
  },
}
/** Session recap · sets, delete dialog. */
export const SessionRecapDelete: Story = {
  name: "Delete a session",
  ...screen(screenSessionRecapSets, { open: 'delete' }),
  parameters: { mockup: { issue: 104 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '#delete-dialog')
    await pressScrim(canvasElement)
    await expectClosed(canvasElement, '#delete-dialog')
    await press(canvasElement, 'Delete this session')
    await expectOpen(canvasElement, '#delete-dialog')
  },
}
/** Session recap · sets. */
export const SessionRecapSets: Story = {
  name: "Sets",
  ...screen(screenSessionRecapSets),
  parameters: { mockup: { issue: 223 } },
}
/** Session recap · no sets logged. */
export const SessionRecapSummaryOnly: Story = {
  name: "No sets logged",
  ...screen(screenSessionRecapSummaryOnly),
  parameters: { mockup: { issue: 223 } },
}
/** Session recap · free recording. */
export const SessionRecapFree: Story = {
  name: "Free recording",
  tags: ['!autodocs', 'draft'],
  ...screen(screenSessionRecapFree),
  parameters: { mockup: { issue: 223 } },
}
/** Session recap · free walk or run, with a More options button in place of Delete. */
export const SessionRecapFreeCreate: Story = {
  name: "Free walk, more options",
  tags: ['!autodocs', 'agreed'],
  ...screen(screenSessionRecapFreeCreate),
  parameters: { mockup: { issue: 224 } },
}
/** Session recap · free walk or run, the More options menu. */
export const SessionRecapFreeMenu: Story = {
  name: "Free walk, menu",
  tags: ['!autodocs', 'agreed'],
  ...screen(screenSessionRecapFreeCreate, { open: 'menu' }),
  parameters: { mockup: { issue: 224 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '.popover-menu')
    await pressScrim(canvasElement)
    await expectClosed(canvasElement, '.popover-menu')
    await press(canvasElement, 'More options')
    expect(find(canvasElement, '.popover-menu')).not.toBeNull()
  },
}
