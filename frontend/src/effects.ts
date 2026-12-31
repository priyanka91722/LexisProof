/** Cursor glow and card spotlight. Skipped on touch screens and for reduced motion. */
export function startEffects() {
  if (!matchMedia("(pointer: fine)").matches || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
  const glow = document.body.appendChild(Object.assign(document.createElement("div"), { className: "glow" }));
  glow.setAttribute("aria-hidden", "true");
  addEventListener("pointermove", e => {
    glow.style.opacity = "1";
    glow.style.transform = `translate(${e.clientX}px, ${e.clientY}px)`;
    const card = (e.target as Element).closest?.<HTMLElement>("dl > div, ul > li > button, ol > li, article, details, aside button, main label.block");
    if (!card) return;
    const box = card.getBoundingClientRect();
    card.classList.add("spot");
    card.style.setProperty("--x", `${e.clientX - box.left}px`);
    card.style.setProperty("--y", `${e.clientY - box.top}px`);
  });
  document.documentElement.addEventListener("pointerleave", () => { glow.style.opacity = "0"; });
}
