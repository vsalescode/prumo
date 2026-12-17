// Aplica o tema antes de pintar a página, para não piscar no tema errado.
try {
  var saved = localStorage.getItem('prumo-theme')
  var dark = saved ? saved === 'dark' : matchMedia('(prefers-color-scheme: dark)').matches
  document.documentElement.dataset.theme = dark ? 'dark' : 'light'
} catch {
  document.documentElement.dataset.theme = 'light'
}
