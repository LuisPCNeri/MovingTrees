// jsdom has no modal <dialog> API: open the dialog in place and turn Escape into the cancel event browsers send
if (typeof HTMLDialogElement !== 'undefined' && !HTMLDialogElement.prototype.showModal) {
  HTMLDialogElement.prototype.showModal = function () {
    this.open = true
  }
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') document.querySelector('dialog[open]')?.dispatchEvent(new Event('cancel', { cancelable: true }))
  })
}
