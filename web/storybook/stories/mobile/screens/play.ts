import { expect, userEvent, waitFor } from 'storybook/test'

// Helpers for the `play` functions of screens with overlays and states (ADR 0036). A screen is drawn in a shadow root,
// so they look inside it. Each story ends with its overlay open, as it starts, so what the docs site shows stays the mockup.

export const rootOf = (canvasElement: HTMLElement) => canvasElement.querySelector('div')!.shadowRoot!

/** The first element of the screen matching a selector, or null. */
export const find = (canvasElement: HTMLElement, selector: string) => rootOf(canvasElement).querySelector<HTMLElement>(selector)

export const expectOpen = (canvasElement: HTMLElement, selector: string) => waitFor(() => expect(find(canvasElement, selector)).not.toBeNull())
export const expectClosed = (canvasElement: HTMLElement, selector: string) => waitFor(() => expect(find(canvasElement, selector)).toBeNull())

/** Press the button with this accessible name (`aria-label`) or, failing that, this text. */
export const press = async (canvasElement: HTMLElement, name: string) => {
  const root = rootOf(canvasElement)
  const button = root.querySelector<HTMLElement>(`[aria-label="${name}"]`) ?? [...root.querySelectorAll<HTMLElement>('button')].find((b) => b.textContent?.trim() === name)
  expect(button, `a button named "${name}"`).toBeTruthy()
  await userEvent.click(button!)
}

/** Press the scrim behind a sheet, a dialog or a menu. */
export const pressScrim = async (canvasElement: HTMLElement) => userEvent.click(find(canvasElement, '.scrim')!)
