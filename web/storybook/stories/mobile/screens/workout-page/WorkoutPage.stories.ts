import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { expect } from 'storybook/test'
import { screen } from '../screen'
import { expectClosed, expectOpen, find, press, pressScrim } from '../play'
import screenWorkoutPageStates from './workout-page-states.html?raw'
import screenWorkoutPagePain from './workout-page-pain.html?raw'
import screenWorkoutPagePlanned from './workout-page-planned.html?raw'

// The Workout page screens of the apps (ADR 0029), drawn with the phone stylesheet (../screens.css).
// The half and full page and their menu, sheets and dialog are one page (ADR 0036): a story only picks where it starts.
// CLEANUP: the screens marked a11y todo carry axe findings the old mockups had (contrast of hints and past days, names of fields); fix them with the screens, then drop the todo.
const meta = {
  title: "Mobile/Screens/Library/Workout page",
  tags: ['!autodocs', 'agreed'],
  parameters: { layout: 'fullscreen', mockup: {}, docs: { canvas: { sourceState: 'none' } } },
} satisfies Meta
export default meta
type Story = StoryObj<typeof meta>

/** Workout page · delete. */
export const WorkoutDelete: Story = {
  name: "Delete",
  ...screen(screenWorkoutPageStates, { open: 'delete' }),
  parameters: { mockup: { issue: 104 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '#delete-dialog')
    await press(canvasElement, 'Cancel')
    await expectClosed(canvasElement, '#delete-dialog')
    await press(canvasElement, 'More options')
    await press(canvasElement, 'Delete')
    await expectOpen(canvasElement, '#delete-dialog')
  },
}
/** Workout page · export sheet. */
export const WorkoutExport: Story = {
  name: "Export",
  ...screen(screenWorkoutPageStates, { open: 'export' }),
  parameters: { mockup: { issue: 152 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '#export-sheet')
    await pressScrim(canvasElement)
    await expectClosed(canvasElement, '#export-sheet')
    await press(canvasElement, 'More options')
    await press(canvasElement, 'Export')
    await expectOpen(canvasElement, '#export-sheet')
  },
}
/** Workout page · menu. */
export const WorkoutMenu: Story = {
  name: "Menu",
  ...screen(screenWorkoutPageStates, { open: 'menu' }),
  parameters: { mockup: { issue: 104 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '.popover-menu')
    await press(canvasElement, 'Export')
    await expectOpen(canvasElement, '#export-sheet')
    await pressScrim(canvasElement)
    await press(canvasElement, 'More options')
    expect(find(canvasElement, '.popover-menu')).not.toBeNull()
  },
}
/** Workout page · half body map, half details. */
export const WorkoutPageBodyMap: Story = {
  name: "Half body map, half details",
  ...screen(screenWorkoutPageStates),
  parameters: { mockup: { issue: 244 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '#muscles-map')
    await press(canvasElement, 'Drag up for the exercises, down for the body map')
    await expectClosed(canvasElement, '#muscles-map')
    await press(canvasElement, 'Drag down for the body map')
    await expectOpen(canvasElement, '#muscles-map')
  },
}
/** Workout page · details full screen. */
export const WorkoutPageDetails: Story = {
  name: "Details full screen",
  ...screen(screenWorkoutPageStates, { state: 'full' }),
  parameters: { mockup: { issue: 244 } },
  play: async ({ canvasElement }) => {
    await expectClosed(canvasElement, '#muscles-map')
    await press(canvasElement, 'Change days')
    await expectOpen(canvasElement, '#plan-sheet')
    await pressScrim(canvasElement)
    await expectClosed(canvasElement, '#plan-sheet')
  },
}
/** Workout page · a worked muscle hurts. */
export const WorkoutPagePain: Story = {
  name: "A worked muscle hurts",
  ...screen(screenWorkoutPagePain),
  parameters: { mockup: { issue: 244 } },
}
/** Workout page · muscles and details. */
export const WorkoutPagePlanned: Story = {
  name: "Muscles and details",
  ...screen(screenWorkoutPagePlanned),
  parameters: { mockup: { issue: 244 } },
}
/** Workout page · plan days. */
export const WorkoutPlan: Story = {
  name: "Plan days",
  ...screen(screenWorkoutPageStates, { open: 'plan' }),
  parameters: { a11y: { test: 'todo' }, mockup: { issue: 104 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '#plan-sheet')
  },
}
/** Workout page · exercise sheet, pulled up. */
export const WorkoutPageExerciseDetailsFull: Story = {
  name: "Exercise sheet, pulled up",
  ...screen(screenWorkoutPageStates, { state: 'full', open: 'exercise-full' }),
  parameters: { mockup: { issue: 359 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '.exercise-sheet--full')
    await press(canvasElement, 'Drag up for more, down to close')
    await expectOpen(canvasElement, '.exercise-sheet--partial')
    await press(canvasElement, 'Drag up for more, down to close')
    await expectOpen(canvasElement, '.exercise-sheet--full')
  },
}
/** Workout page · exercise sheet. */
export const WorkoutPageExerciseDetails: Story = {
  name: "Exercise sheet",
  ...screen(screenWorkoutPageStates, { open: 'exercise' }),
  parameters: { mockup: { issue: 359 } },
  play: async ({ canvasElement }) => {
    await expectOpen(canvasElement, '.exercise-sheet--partial')
    expect(find(canvasElement, '[aria-label="Close"]')).not.toBeNull()
  },
}
