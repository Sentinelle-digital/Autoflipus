/** État du menu plein écran, partagé avec les scènes 3D qu'il recouvre. */
export const MENU_EVENT = 'af:menu';
let open = false;

export const isMenuOpen = () => open;

export function setMenuOpen(next: boolean) {
  if (open === next) return;
  open = next;
  window.dispatchEvent(new Event(MENU_EVENT));
}
