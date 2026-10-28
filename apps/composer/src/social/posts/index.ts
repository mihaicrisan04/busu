import type { Post } from "../post";
import intro from "./2026-10-intro";
import introMeme from "./2026-10-intro-meme";

// newest first; every post here renders with `mise run social:render`
export const posts: Post[] = [
  intro,
  // draft: the meme format, kept for a later post
  introMeme,
];
