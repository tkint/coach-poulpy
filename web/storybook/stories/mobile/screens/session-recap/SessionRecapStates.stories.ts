import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { expect, userEvent, waitFor } from 'storybook/test'
import { screen } from '../screen'
import screenSessionRecapStates from './session-recap-sets-states.html?raw'

// The sets recap with its states and overlays on one page (ADR 0036), drawn with the phone stylesheet (../screens.css).
// One markup file holds the base screen, its two states (muscles, list open) and its share sheet and delete dialog; each
// story only chooses where the page starts, and every tap works, so the docs site shows a sheet opening on its screen.
const meta = {
  title: "Mobile/Screens/Home/Sessions/Session recap, one page",
  tags: ['!autodocs', 'draft'],
  parameters: { layout: 'fullscreen', mockup: { issue: 353 }, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

const root = (canvasElement: HTMLElement) => canvasElement.querySelector('div')!.shadowRoot!
const press = async (canvasElement: HTMLElement, label: string) => {
  const button = root(canvasElement).querySelector<HTMLElement>(`[aria-label="${label}"]`)
  expect(button).not.toBeNull()
  await userEvent.click(button!)
}

/** The recap with the muscles on top; the handle opens the list, and the buttons open the sheet and the dialog. */
export const Muscles: Story = {
  name: "Muscles",
  ...screen(screenSessionRecapStates),
  play: async ({ canvasElement }) => {
    expect(root(canvasElement).querySelector('#muscles-map')).not.toBeNull()
    await press(canvasElement, 'Drag up for the exercises')
    await waitFor(() => expect(root(canvasElement).querySelector('#muscles-map')).toBeNull())
    await press(canvasElement, 'Drag down to see the muscles')
    await waitFor(() => expect(root(canvasElement).querySelector('#muscles-map')).not.toBeNull())
  },
}
/** The recap with the exercise list open. */
export const ListOpen: Story = {
  name: "List open",
  ...screen(screenSessionRecapStates, { state: 'full' }),
  play: async ({ canvasElement }) => {
    expect(root(canvasElement).querySelector('.detail-sheet--full')).not.toBeNull()
  },
}
/** The share sheet over the recap. */
export const Share: Story = {
  name: "Share sheet",
  ...screen(screenSessionRecapStates, { open: 'share' }),
  play: async ({ canvasElement }) => {
    expect(root(canvasElement).querySelector('#share-sheet')).not.toBeNull()
    await press(canvasElement, 'Close')
    await waitFor(() => expect(root(canvasElement).querySelector('#share-sheet')).toBeNull())
    await press(canvasElement, 'Share this session')
    await waitFor(() => expect(root(canvasElement).querySelector('#share-sheet')).not.toBeNull())
  },
}
/** The delete dialog over the recap. */
export const Delete: Story = {
  name: "Delete dialog",
  ...screen(screenSessionRecapStates, { open: 'delete' }),
  play: async ({ canvasElement }) => {
    expect(root(canvasElement).querySelector('#delete-dialog')).not.toBeNull()
    await userEvent.click(root(canvasElement).querySelector<HTMLElement>('.scrim')!)
    await waitFor(() => expect(root(canvasElement).querySelector('#delete-dialog')).toBeNull())
    await press(canvasElement, 'Delete this session')
    await waitFor(() => expect(root(canvasElement).querySelector('#delete-dialog')).not.toBeNull())
  },
}
