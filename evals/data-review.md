# Food data review (chunk 8b)

**For Yaksh.** Chunk 8b changed what calorie numbers the app will show. Most of it is mechanical
and sourced; the items below are the judgement calls. Tick `[x]`, or write the right answer
next to an item. Full before/after for every corrected row: `evals/db-audit.md` (generated).

## What changed, in brief

- **Fried foods (125 rows).** INDB recipes count all the frying oil as eaten: a poori was 921 kcal,
  a bowl of dum aloo 4,576. Fix: keep INDB's non-fat part of each recipe and set fat to the
  *measured* fat content of a comparable USDA fried food (poori ← Navajo frybread 12.2%, vada ←
  falafel 17.8%, pakora ← onion rings 25.2%, samosa ← empanada 18.4%, kofta curry ← sweet-and-sour
  chicken 12.7%, …: `tools/fried_classes.csv`). Results: poori **83** kcal, samosa **178**, aloo
  bonda **216**, 1 katori dum aloo **252**.
- **Soups (28 rows)** had realistic kcal but ~10× the protein and fat (egg drop soup: 13 g fat per
  100 g). Macros scaled to the kcal. 6 other rows had the reverse problem; kcal recomputed.
- **Not offered any more:** premixes, infant foods, spice powders, stocks, base sauces, icings,
  squash concentrates (61 rows), plus 3 hidden (INDB boiled egg, and two in item 3). This removed the one unseen silent error ("mix veg" → a premix).
- **Added (USDA, public domain):** boiled egg (INDB's counted the boiling water: 151 g an egg),
  tofu, walnuts, peanut butter, chicken breast, black/green tea, black coffee, cola, french fries,
  pav.
- **Portions:** katori 150 ml · bowl 300 ml · glass 250 ml · cup 150 ml · spoons 15/5 ml, always,
  instead of INDB's own "bowl" (which ranges 120–700 g). Pieces and plates use the food's own
  serving, unless that serving is a whole recipe (> 500 g or > 1,000 kcal), in which case the
  app asks. Handful of nuts = 28 g, one nariyal pani = 206 g, omelette = 2 eggs (all USDA).
- **"No sugar" on a drink** removes the recipe's free sugar (chai: 24 → 9 kcal a 150 ml cup); "less"
  removes half; "extra" adds a teaspoon per cup.

## 1. Plate and drink definitions — please check each

These are drafts (`tools/composites.csv`). Numbers are what the app computes now.

- [ ] **Chole bhature** = 2 bhatura + 1 katori chole → 208 g, **453 kcal**. *(See item 2: INDB's
      bhatura is small.)*
- [ ] **Pav bhaji** = 2 pav + 1.5 katori bhaji + 1 tbsp butter → 309 g, **540 kcal**. INDB's
      "Pav bhaji" turned out to be the bhaji alone (renamed "Pav bhaji - bhaji only").
- [ ] **Vada pav** = 1 pav + 1 aloo bonda (= batata vada) → **326 kcal**. No chutney counted.
- [ ] **Dal / rajma / chole / kadhi chawal** = 1 katori + 1 plate rice (300 g) → 444 / 567 / 597 /
      570 kcal. Is a 300 g "plate" of rice right for a combo plate, or should it be ~1.5 katori?
      Dal = INDB "Mixed dal".
- [ ] **Thali (home)** = 2 roti + 1 katori dal + 1 katori aloo gobhi + ½ plate rice + 1 katori
      curd → 672 g, **665 kcal**. Very much a guess at "a typical thali".
- [ ] **Chaas** = 100 g curd + 150 g water per glass → **61 kcal**. Also answers to "buttermilk".
- [ ] **Haldi doodh** = 1 glass milk → 153 kcal. With sugar or honey usually? If so, how much?
- [ ] **Badam milk** = 1 glass milk + 6 almonds + 2 tsp sugar → **227 kcal**.

## 2. Piece sizes that look small

INDB's recipe yields are smaller than restaurant pieces. The correction keeps INDB's size.

- [ ] **Bhatura**: 29 g, 104 kcal. A restaurant bhatura is often 2–3× that. Keep INDB's, or
      define a plate of chole bhature with larger bhature?
- [ ] **Medu vada**: 23 g, 81 kcal. Typical is 40–50 g.

## 3. Still doubtful after correction

- [ ] **Gulab jamun**: still 370 kcal a piece (INDB's piece includes all the syrup it was soaked
      in: 95 g). Typical is ~150. Options: keep, hide, or find a sourced value.
- [ ] **Two rows hidden** because nothing explains their fat and I won't invent a fix: Vegetable
      yakhni (43.8% fat), Creamed spinach and mushroom (44.1%). OK?
- [ ] **INDB plates** are used as one plate when ≤ 500 g and ≤ 1,000 kcal: boiled rice 300 g,
      onion pakora 254 g (774 kcal), paneer pulao 386 g (799 kcal). Bhel puri's 460 g / 1,417 kcal
      plate exceeds the cap, so the app will ask. Are those caps right?

## 4. Foods still missing — need a source or a decision

- **Raw paneer**: SR Legacy has no paneer (or queso fresco). IFCT has it, but its npm package is
  AGPL. A paneer-dish row is never right for "paneer".
- **Need a source**: jalebi, momos, papad, pani puri, pongal, manchow soup, chaats (sev puri, chole
  chaat, samosa chaat), baati, litti, chokha, chunda, misal pav, maggi, mango lassi, rusk, kurkure.
- [ ] **Aloo tikki**: USDA "Potato pancakes" (grated potato, egg, flour, fried; 268 kcal/100 g) is
      close. Use it for aloo tikki?
- Matcher backlog from chunk 8 (nimbu pani → Lemonade, rasgola spellings, hakka noodles, jeera
  aloo, anaar) is unchanged: those are fresh/unseen rows, fixed before ship without a new number.
