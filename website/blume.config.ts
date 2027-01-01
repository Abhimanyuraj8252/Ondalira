import { defineConfig } from "blume";

export default defineConfig({
  title: "Ondalira",
  description:
    "Ondalira is a premium Android media player by Abhimanyu Raj, powered by libmpv, with deep playback controls, libraries, streaming, subtitles, plugins, and scripting.",
  logo: {
    href: "/",
    image: "/images/ondalira-logo.png",
    text: "Ondalira",
  },
  banner: {
    content: "Ondalira for Android is here",
    link: {
      href: "https://github.com/Abhimanyuraj8252/Ondalira/releases/latest",
      text: "View release",
    },
  },
  content: {
    root: "content",
  },
  navigation: {
    actions: [
      { href: "/docs", label: "Docs" },
      { href: "https://github.com/Abhimanyuraj8252/Ondalira/releases", label: "Releases" },
    ],
    cta: {
      href: "https://github.com/Abhimanyuraj8252/Ondalira/releases/latest",
      label: "Download",
    },
    repo: true,
  },
  search: {
    provider: "orama",
    popular: [
      { href: "/docs/getting-started/installation", icon: "download", label: "Install Ondalira" },
      { href: "/docs/playback/controls-and-gestures", icon: "gamepad-2", label: "Player controls" },
      { href: "/docs/customization/custom-commands", icon: "terminal", label: "Scripting API" },
    ],
  },
  ai: {
    api: true,
    llmsTxt: {
      enabled: true,
      details:
        "Ondalira is an Android media player by Abhimanyu Raj, built on libmpv. Use these docs for installation, playback, libraries, streaming, configuration, plugins, and the Lua/JavaScript bridge.",
    },
  },
  deployment: {
    output: "static",
  },
  github: {
    owner: "Abhimanyuraj8252",
    repo: "Ondalira",
    branch: "main",
    dir: "website/content",
  },
  seo: {
    og: {
      logo: false,
      palette: {
        accent: "#0e7c86",
        background: "#fff6e9",
        border: "#e8d9b8",
        foreground: "#062a33",
        muted: "#5b7370",
      },
      titles: {
        "/": "Ondalira - Android media, without the noise",
      },
    },
    software: {
      applicationCategory: "MultimediaApplication",
      license: "AGPL-3.0-or-later",
      name: "Ondalira",
      operatingSystem: "Android 8.0 and newer",
      price: 0,
      sameAs: ["https://github.com/Abhimanyuraj8252/Ondalira"],
    },
  },
  theme: {
    accent: {
      dark: "#43d9c3",
      light: "#0b6560",
    },
    action: "#0e7c86",
    background: {
      dark: "#06222b",
      light: "#fff6e9",
    },
    backgroundImage: {
      dark: "radial-gradient(circle at 85% 0%, rgba(46, 196, 182, 0.16), transparent 34%)",
      light: "radial-gradient(circle at 85% 0%, rgba(229, 199, 135, 0.28), transparent 36%)",
    },
    fonts: {
      body: { name: "Plus Jakarta Sans", weights: [400, 500, 600, 700] },
      display: { name: "Sora", weights: [600, 700, 800] },
      mono: "ibm-plex-mono",
    },
    mode: "system",
    radius: "lg",
  },
});
