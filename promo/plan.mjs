// Which parts are to be drawn: promo/render.json says into how many parts each film is cut
import { readFileSync } from 'node:fs'; const { films } = JSON.parse(readFileSync(new URL('render.json', import.meta.url))), names = Object.keys(films);
console.log('jobs=' + JSON.stringify(names.flatMap(film => Array.from({ length: films[film] }, (_, part) => ({ film, part, parts: films[film] }))))); console.log('films=' + JSON.stringify(names));
