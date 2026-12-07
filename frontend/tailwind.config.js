/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ["./src/**/*.{js,jsx,ts,tsx}"],
  theme: {
    extend: {
      colors: {
        cinema: {
          black: '#0a0a0a',
          dark: '#111111',
          card: '#1a1a1a',
          border: '#2a2a2a',
          red: '#e50914',
          gold: '#f5c518',
          text: '#e5e5e5',
          muted: '#999999',
        }
      },
      fontFamily: {
        cinema: ['Georgia', 'serif'],
      }
    },
  },
  plugins: [],
}
