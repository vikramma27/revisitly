const REEL = [[0, 0], [2.85, 2.85], [3.2, 3.05], [4.1, 3.95], [5.4, 4.55], [10.95, 10.1]];
/** The part of the way (0-1) at which the film shows the moment s. */
export const partAt = s => { let k = 0; while (k < REEL.length - 2 && REEL[k + 1][1] < s) k++; const [a, b] = [REEL[k], REEL[k + 1]]; return (a[0] + (b[0] - a[0]) * (s - a[1]) / (b[1] - a[1])) / 10.95; };
