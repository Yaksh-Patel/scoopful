# Golden set — review sheet

237 rows. Generated from `tools/golden_source.py` — **edit there, not here.**
Rules: `evals/CONVENTIONS.md`. `?` means deliberately not scored (genuinely vague).

Tick a row once you agree with it. Note anything wrong next to it and I will fix the source.

## english (25)

- [X] `english-001` **I had 2 rotis and a bowl of dal** → roti × 2 piece · dal × 1 bowl
- [ ] `english-002` **one plate of rice with dal** → rice × 1 plate · dal × 1 katori --> dal quantity is not mentioned, so should not assume 1 katori
- [X] `english-003` **I had 3 idlis with sambar** → idli × 3 piece · sambar × 1 katori
- [X] `english-004` **a glass of milk** → milk × 1 glass
- [X] `english-005` **two boiled eggs** → boiled egg × 2 piece
- [ ] `english-006` **masala dosa with coconut chutney** → masala dosa × 1 piece · coconut chutney × 1 ? --> coconut chutney 1 katori maybe
- [X] `english-007` **a bowl of poha** → poha × 1 bowl
- [X] `english-008` **one banana and an apple** → banana × 1 piece · apple × 1 piece
- [X] `english-009` **cup of tea with two biscuits** → chai × 1 cup · biscuit × 2 piece
- [ ] `english-010` **aloo paratha with curd** → aloo paratha × 1 piece · curd × 1 katori --> quantity of both are not mentioned
- [X] `english-011` **chicken biryani, one plate** → chicken biryani × 1 plate
- [ ] `english-012` **three chapatis, paneer butter masala and salad** → roti × 3 piece · paneer butter masala × 1 katori · salad × 1 bowl --> quantity of paneer butter masala not mentioned
- [ ] `english-013` **a small bowl of curd rice** → curd rice × 1 bowl --> bowl sizes to be differently used maybe?
- [X] `english-014` **2 samosas** → samosa × 2 piece
- [ ] `english-015` **half a plate of chole bhature** → chole bhature × 0.5 plate --> half plate chole bhature doesn't clarify what is half, chole half bowl or bhatura half?
- [ ] `english-016` **rajma with rice** → rajma × 1 katori · rice × 1 plate --> quantity not mentioned of either
- [X] `english-017` **a glass of mango lassi** → mango lassi × 1 glass
- [X] `english-018` **200 grams of paneer tikka** → paneer tikka × 200 gram
- [X] `english-019` **one masala omelette and two slices of bread** → omelette × 1 piece · bread × 2 slice
- [ ] `english-020` **a bowl of oats with milk** → oats × 1 bowl · milk × ? ? --> milk quantity not mentioned
- [X] `english-021` **4 pieces of gulab jamun** → gulab jamun × 4 piece
- [X] `english-022` **a cup of black coffee** → black coffee × 1 cup
- [ ] `english-023` **dal makhani and two butter naan** → dal makhani × 1 katori · butter naan × 2 piece --> dal makhani quantity not mentioned
- [X] `english-024` **grilled chicken breast 150 g** → grilled chicken × 150 gram
- [ ] `english-025` **a handful of almonds** → almonds × ? ? --> handful quantity not clear use katori or bowl or maybe exact numbers of almonds

## hinglish (40)

- [ ] `hinglish-001` **2 roti aur dal** → roti × 2 piece · dal × 1 katori --> dal quantity not mentioned
- [ ] `hinglish-002` **ek plate chawal aur rajma** → rice × 1 plate · rajma × 1 katori --> rajma quantity not mentioned
- [ ] `hinglish-003` **aaj lunch mein 3 chapati, bhindi ki sabzi aur dahi** → roti × 3 piece · bhindi sabzi × 1 katori · curd × 1 katori --> bhindi sabji and curd quantity unclear
- [ ] `hinglish-004` **breakfast: 2 aloo paratha with butter** → aloo paratha × 2 piece · butter × ? ? --> butter quantity unclear
- [X] `hinglish-005` **ek katori dal tadka aur 2 roti** → dal tadka × 1 katori · roti × 2 piece
- [ ] `hinglish-006` **chai aur 2 biscuit** → chai × 1 cup · biscuit × 2 piece --> chai quantity unclear
- [X] `hinglish-007` **1 bowl maggi** → maggi × 1 bowl
- [ ] `hinglish-008` **do idli ek vada sambar ke saath** → idli × 2 piece · vada × 1 piece · sambar × 1 katori --> sambar quantity unclear
- [ ] `hinglish-009` **poha with chai** → poha × 1 plate · chai × 1 cup --> poha and chai quantity unclear
- [ ] `hinglish-010` **dinner mein khichdi aur papad** → khichdi × 1 plate · papad × 1 piece --> khichdi quantity unclear
- [X] `hinglish-011` **ek glass doodh haldi wala** → haldi doodh × 1 glass
- [X] `hinglish-012` **2 boiled egg aur toast** → boiled egg × 2 piece · toast × 1 slice
- [ ] `hinglish-013` **paneer butter masala with 2 naan** → paneer butter masala × 1 katori · naan × 2 piece --> paneer butter masala quantity unclear
- [ ] `hinglish-014` **chole bhature ek plate** → chole bhature × 1 plate --> quantity unclear of each thing
- [ ] `hinglish-015` **3 puri aur aloo sabzi** → puri × 3 piece · aloo sabzi × 1 katori --> aloo sabji quantity unclear
- [ ] `hinglish-016` **masala dosa aur filter coffee** → masala dosa × 1 piece · filter coffee × 1 cup --> masala dosa can be assumed only one here but filter coffee quantity unclear
- [ ] `hinglish-017` **ek plate veg biryani with raita** → veg biryani × 1 plate · raita × 1 katori --> raita quantity unclear
- [ ] `hinglish-018` **evening snack: 2 samosa aur chai** → samosa × 2 piece · chai × 1 cup --> chai quantity unclear
- [ ] `hinglish-019` **half plate pav bhaji** → pav bhaji × 0.5 plate --> how many pavs and how much bhaji in half plate?
- [ ] `hinglish-020` **kadhi chawal** → kadhi × 1 katori · rice × 1 plate --> quantity unclear of all
- [ ] `hinglish-021` **dal chawal and salad** → dal × 1 katori · rice × 1 plate · salad × 1 bowl --> quantity unclear of all
- [X] `hinglish-022` **ek banana aur 10 badam** → banana × 1 piece · almonds × 10 piece
- [ ] `hinglish-023` **2 slice bread with peanut butter** → bread × 2 slice · peanut butter × ? ? --> peanut butter quantity unclear
- [ ] `hinglish-024` **upma aur coconut chutney** → upma × 1 plate · coconut chutney × 1 ? --> quantity unclear of how much upma and coconut chutney
- [X] `hinglish-025` **lassi ek glass** → lassi × 1 glass
- [X] `hinglish-026` **2 gulab jamun after dinner** → gulab jamun × 2 piece
- [X] `hinglish-027` **aloo tikki 2 piece** → aloo tikki × 2 piece
- [ ] `hinglish-028` **fish curry rice** → fish curry × 1 katori · rice × 1 plate --> quantity unclear of all
- [ ] `hinglish-029` **ek omelette 2 ande ka** → omelette × 1 piece --> omlette size can vary based on number of eggs so define 1 omlette to be of 2 eggs maybe
- [X] `hinglish-030` **sprouts salad ek bowl** → sprouts salad × 1 bowl
- [ ] `hinglish-031` **matar paneer aur jeera rice** → matar paneer × 1 katori · jeera rice × 1 plate --> quantity unclear of all
- [ ] `hinglish-032` **chicken curry with 3 roti** → chicken curry × 1 katori · roti × 3 piece --> chicken curry quantity unclear
- [X] `hinglish-033` **ek kulhad chai** → chai × 1 cup
- [X] `hinglish-034` **2 ladoo aur 1 glass doodh** → ladoo × 2 piece · milk × 1 glass
- [X] `hinglish-035` **pani puri 6 piece** → pani puri × 6 piece
- [ ] `hinglish-036` **1 plate momos** → momos × 1 plate --> number of momos in one plate?
- [ ] `hinglish-037` **sambar rice ek plate** → sambar rice × 1 plate --> quantity unclear of all
      also accepted → sambar × 1 katori · rice × 1 plate --> this can be correct but still not enough clear from the prompt (maybe followup on saying write in bowl or katori quantity)
- [ ] `hinglish-038` **thali: 2 roti, dal, sabzi, chawal, dahi** → roti × 2 piece · dal × 1 katori · sabzi × 1 katori · rice × 1 plate · curd × 1 katori --> quantity unclear except of rotis
- [X] `hinglish-039` **green tea, no sugar** → green tea × 1 cup
- [X] `hinglish-040` **ek mango shake** → mango shake × 1 glass

## hindi (20)

- [X] `hindi-001` **maine do roti aur ek katori dal khayi** → roti × 2 piece · dal × 1 katori
- [X] `hindi-002` **subah ek kap chai pi** → chai × 1 cup
- [ ] `hindi-003` **dopahar ko chawal aur rajma khaya** → rice × 1 plate · rajma × 1 katori --> quantity unclear for both
- [ ] `hindi-004` **raat ko teen roti aur aloo gobhi** → roti × 3 piece · aloo gobhi × 1 katori --> aloo gobhi quantity unclear
- [X] `hindi-005` **ek gilaas doodh piya** → milk × 1 glass
- [ ] `hindi-006` **char idli aur sambar** → idli × 4 piece · sambar × 1 katori --> sambar quantity unclear
- [X] `hindi-007` **do kele khaye** → banana × 2 piece
- [X] `hindi-008` **ek plate poha khaya nashte mein** → poha × 1 plate --> plate, bowl, katori if they are assumed to be of different sizes than need to have clear meaning of size difference
- [X] `hindi-009` **paanch badam aur ek seb** → almonds × 5 piece · apple × 1 piece
- [ ] `hindi-010` **do paratha dahi ke saath** → paratha × 2 piece · curd × 1 katori --> curd quantity unclear
- [X] `hindi-011` **ek katori kheer** → kheer × 1 katori
- [ ] `hindi-012` **teen puri aur halwa** → puri × 3 piece · halwa × 1 katori --> halwa quantity unclear
- [X] `hindi-013` **ek gilas lassi** → lassi × 1 glass
- [ ] `hindi-014` **do samose aur hari chutney** → samosa × 2 piece · green chutney × 1 ? --> chutney quantity unclear
- [X] `hindi-015` **ek plate biryani** → biryani × 1 plate
- [X] `hindi-016` **nashte mein do anda** → egg × 2 piece
- [X] `hindi-017` **ek katori moong dal** → moong dal × 1 katori
- [X] `hindi-018` **sham ko ek kap coffee** → coffee × 1 cup
- [ ] `hindi-019` **teen chapati aur palak paneer** → roti × 3 piece · palak paneer × 1 katori --> palak paneer quantity unclear
- [ ] `hindi-020` **ek nariyal pani** → coconut water × 1 ? --> glass, ml or some other quantity for liquid things

## fractions (20)

- [X] `fractions-001` **aadha katori dal** → dal × 0.5 katori
- [X] `fractions-002` **dedh roti** → roti × 1.5 piece
- [ ] `fractions-003` **dhai roti aur sabzi** → roti × 2.5 piece · sabzi × 1 katori --> sabji quantity unclear
- [X] `fractions-004` **paune do glass doodh** → milk × 1.75 glass
- [X] `fractions-005` **sawa katori chawal** → rice × 1.25 katori
- [X] `fractions-006` **sawa do roti** → roti × 2.25 piece
- [X] `fractions-007` **half glass juice** → juice × 0.5 glass
- [X] `fractions-008` **one and a half plates of biryani** → biryani × 1.5 plate
- [ ] `fractions-009` **aadhi plate chole bhature** → chole bhature × 0.5 plate --> chole bhature quantity of each thing unclear in one plate and each has different nutrition values
- [X] `fractions-010` **1/2 cup oats** → oats × 0.5 cup
- [X] `fractions-011` **2.5 roti** → roti × 2.5 piece
- [ ] `fractions-012` **teen-chaar biscuit** → biscuit × ? piece --> when said 3-4 than assume average of 3 and 4 or said numbers
- [X] `fractions-013` **quarter plate rice** → rice × 0.25 plate
- [ ] `fractions-014` **ek-do idli** → idli × ? piece --> again take average of 1-2
- [X] `fractions-015` **aadha kela** → banana × 0.5 piece
- [X] `fractions-016` **dedh katori rajma** → rajma × 1.5 katori
- [X] `fractions-017` **paune glass lassi** → lassi × 0.75 glass
- [X] `fractions-018` **double roti 2 slice** → bread × 2 slice
- [X] `fractions-019` **two and half chapatis** → roti × 2.5 piece
- [X] `fractions-020` **teen chauthai katori dal** → dal × 0.75 katori

## measures (15)

- [X] `measures-001` **200g paneer** → paneer × 200 gram
- [X] `measures-002` **300 ml milk** → milk × 300 millilitre
- [X] `measures-003` **1 tbsp ghee** → ghee × 1 tablespoon
- [X] `measures-004` **2 teaspoon sugar in chai** → sugar × 2 teaspoon · chai × 1 cup
- [X] `measures-005` **100 gram rice** → rice × 100 gram
- [X] `measures-006` **250ml lassi** → lassi × 250 millilitre
- [X] `measures-007` **50 grams almonds** → almonds × 50 gram
- [X] `measures-008` **2 chammach ghee** → ghee × 2 ? --> 2 tablespoon here
- [X] `measures-009` **1 tsp honey** → honey × 1 teaspoon
- [X] `measures-010` **150 g chicken breast** → chicken breast × 150 gram
- [X] `measures-011` **500ml coconut water** → coconut water × 500 millilitre
- [X] `measures-012` **half kg watermelon** → watermelon × 500 gram
- [X] `measures-013` **1 litre buttermilk** → chaas × 1000 millilitre
- [X] `measures-014` **3 tablespoon peanut butter** → peanut butter × 3 tablespoon
- [X] `measures-015` **80 gm oats** → oats × 80 gram

## implicit (15) --> good to have implicit but still ask on followup that do you mean one katori, one cup, 1 piece, 1 bowl, 1 plate etc for relevant thing

- [ ] `implicit-001` **dal** → dal × 1 katori
- [ ] `implicit-002` **roti** → roti × 1 piece
- [ ] `implicit-003` **chai** → chai × 1 cup
- [ ] `implicit-004` **biryani** → biryani × 1 plate
- [ ] `implicit-005` **milk** → milk × 1 glass
- [ ] `implicit-006` **apple** → apple × 1 piece
- [ ] `implicit-007` **rajma chawal** → rajma × 1 katori · rice × 1 plate
- [X] `implicit-008` **2 dosa** → dosa × 2 piece
- [ ] `implicit-009` **curd** → curd × 1 katori
- [ ] `implicit-010` **samosa** → samosa × 1 piece
- [X] `implicit-011` **3 paratha** → paratha × 3 piece
- [ ] `implicit-012` **maggi** → maggi × 1 bowl
- [ ] `implicit-013` **kheer** → kheer × 1 katori
- [ ] `implicit-014` **lassi** → lassi × 1 glass
- [ ] `implicit-015` **poha** → poha × 1 plate

## multi (20) --> handful is unclear and for the ones where explicitly not mentioned quantity we can introduce of asking in followup of "do you mean..." after first assuming? etc

- [ ] `multi-001` **2 roti, dal, bhindi, salad aur dahi** → roti × 2 piece · dal × 1 katori · bhindi sabzi × 1 katori · salad × 1 bowl · curd × 1 katori
- [ ] `multi-002` **breakfast: 2 eggs, 2 toast, 1 banana, black coffee** → egg × 2 piece · toast × 2 slice · banana × 1 piece · black coffee × 1 cup
- [ ] `multi-003` **idli 3, vada 1, sambar, chutney, filter coffee** → idli × 3 piece · vada × 1 piece · sambar × 1 katori · chutney × 1 ? · filter coffee × 1 cup
- [ ] `multi-004` **lunch was 3 roti, paneer, dal makhani, jeera rice and raita** → roti × 3 piece · paneer × 1 katori · dal makhani × 1 katori · jeera rice × 1 plate · raita × 1 katori
- [ ] `multi-005` **chai, 2 rusk, 1 apple, handful of peanuts** → chai × 1 cup · rusk × 2 piece · apple × 1 piece · peanuts × ? ?
- [ ] `multi-006` **poha, ek kela, aur ek glass doodh** → poha × 1 plate · banana × 1 piece · milk × 1 glass
- [ ] `multi-007` **2 paratha, achar, dahi, chai** → paratha × 2 piece · pickle × 1 ? · curd × 1 katori · chai × 1 cup
- [ ] `multi-008` **dinner: 2 roti, chicken curry, salad, 1 gulab jamun** → roti × 2 piece · chicken curry × 1 katori · salad × 1 bowl · gulab jamun × 1 piece
- [ ] `multi-009` **rice, sambar, rasam, papad, curd** → rice × 1 plate · sambar × 1 katori · rasam × 1 katori · papad × 1 piece · curd × 1 katori
- [ ] `multi-010` **oats, 5 almonds, 2 walnuts, green tea** → oats × 1 bowl · almonds × 5 piece · walnuts × 2 piece · green tea × 1 cup
- [ ] `multi-011` **3 puri, chole, halwa aur lassi** → puri × 3 piece · chole × 1 katori · halwa × 1 katori · lassi × 1 glass
- [ ] `multi-012` **veg sandwich, french fries, cold coffee** → veg sandwich × 1 piece · french fries × 1 plate · cold coffee × 1 glass
- [ ] `multi-013` **ek plate rajma chawal, raita aur salad** → rajma × 1 katori · rice × 1 plate · raita × 1 katori · salad × 1 bowl
- [ ] `multi-014` **2 dosa, sambar, 2 idli, coffee** → dosa × 2 piece · sambar × 1 katori · idli × 2 piece · coffee × 1 cup
- [ ] `multi-015` **maggi, 1 boiled egg, chai** → maggi × 1 bowl · boiled egg × 1 piece · chai × 1 cup
- [ ] `multi-016` **chicken biryani, raita, mirchi ka salan, 1 coke** → chicken biryani × 1 plate · raita × 1 katori · mirchi ka salan × 1 katori · coke × 1 ?
- [ ] `multi-017` **fruit bowl: apple, banana, papaya, grapes** → apple × ? ? · banana × ? ? · papaya × ? ? · grapes × ? ?
- [ ] `multi-018` **2 aloo paratha, 1 katori dahi, achar, 1 glass lassi** → aloo paratha × 2 piece · curd × 1 katori · pickle × 1 ? · lassi × 1 glass
- [ ] `multi-019` **khichdi, kadhi, papad, ghee 1 chammach** → khichdi × 1 plate · kadhi × 1 katori · papad × 1 piece · ghee × 1 ?
- [ ] `multi-020` **upma, coconut chutney, banana, chai** → upma × 1 plate · coconut chutney × 1 ? · banana × 1 piece · chai × 1 cup

## combos (12) --> for the unclear ones follwup part

- [ ] `combos-001` **dal chawal** → dal × 1 katori · rice × 1 plate
- [ ] `combos-002` **rajma chawal ek plate** → rajma × 1 katori · rice × 1 plate
- [ ] `combos-003` **chole chawal** → chole × 1 katori · rice × 1 plate
- [ ] `combos-004` **puri sabzi** → puri × ? piece · sabzi × 1 katori
- [ ] `combos-005` **curd rice** → curd rice × 1 plate
- [ ] `combos-006` **chole bhature** → chole bhature × 1 plate
- [ ] `combos-007` **pav bhaji** → pav bhaji × 1 plate
- [ ] `combos-008` **sambar rice** → sambar rice × 1 plate
      also accepted → sambar × 1 katori · rice × 1 plate
- [ ] `combos-009` **roti sabzi** → roti × ? piece · sabzi × 1 katori
- [ ] `combos-010` **dal roti** → dal × 1 katori · roti × ? piece
- [ ] `combos-011` **masala dosa** → masala dosa × 1 piece
- [ ] `combos-012` **egg fried rice** → egg fried rice × 1 plate

## noise (12)

- [X] `noise-001` **for breakfast today I had 2 idlis** → idli × 2 piece
- [ ] `noise-002` **lunch @1pm: dal rice** → dal × 1 katori · rice × 1 plate --> unclear on quantities
- [X] `noise-003` **just had a cup of chai, feeling sleepy** → chai × 1 cup
- [X] `noise-004` **mom made aloo paratha, I ate 2** → aloo paratha × 2 piece
- [X] `noise-005` **at office canteen - 1 plate veg pulao** → veg pulao × 1 plate
- [ ] `noise-006` **yesterday dinner 3 roti and paneer** → roti × 3 piece · paneer × 1 katori --> paneer quantity unclear
- [ ] `noise-007` **post workout: 1 banana and a protein shake** → banana × 1 piece · protein shake × 1 glass --> shake quantity unclear
- [X] `noise-008` **snack time!! 2 samosa 🙂** → samosa × 2 piece
- [X] `noise-009` **had chai twice today** → chai × 2 cup
- [X] `noise-010` **skipped lunch, only had an apple** → apple × 1 piece
- [ ] `noise-011` **around 4pm ate some bhel puri** → bhel puri × ? plate --> assume 1 plate but still follow up
- [ ] `noise-012` **Breakfast - poha. Lunch - dal chawal. Dinner - 2 roti sabzi** → poha × 1 plate · dal × 1 katori · rice × 1 plate · roti × 2 piece · sabzi × 1 katori --> some quantities unclear followup

## typos (12)

- [ ] `typos-001` **2 chapatti and daal** → roti × 2 piece · dal × 1 katori --> dal quantity unclear
- [ ] `typos-002` **panner butter masala** → paneer butter masala × 1 katori --> paneer butter masala quantity unclear
- [X] `typos-003` **3 idly** → idli × 3 piece
- [X] `typos-004` **biriyani** → biryani × 1 plate
- [X] `typos-005` **1 glas milk** → milk × 1 glass
- [X] `typos-006` **samosaa 2** → samosa × 2 piece
- [X] `typos-007` **dosai 2** → dosa × 2 piece
- [ ] `typos-008` **chiken curry with rice** → chicken curry × 1 katori · rice × 1 plate --> quantities unclear
- [X] `typos-009` **omlet** → omelette × 1 piece
- [ ] `typos-010` **rajmah chawal** → rajma × 1 katori · rice × 1 plate --> quantities unclear
- [X] `typos-011` **gulab jamon 2** → gulab jamun × 2 piece
- [X] `typos-012` **2 parathe** → paratha × 2 piece

## counts (10)

- [X] `counts-001` **a couple of rotis** → roti × 2 piece
- [X] `counts-002` **a dozen grapes** → grapes × 12 piece
- [ ] `counts-003` **few biscuits** → biscuit × ? piece --> ask back or followup
- [X] `counts-004` **a pair of samosas** → samosa × 2 piece
- [X] `counts-005` **3 rotis** → roti × 3 piece
- [X] `counts-006` **two idlis and one vada** → idli × 2 piece · vada × 1 piece
- [X] `counts-007` **5 jalebis** → jalebi × 5 piece
- [X] `counts-008` **4 slices of pizza** → pizza × 4 slice
- [X] `counts-009` **2 ladoos** → ladoo × 2 piece
- [X] `counts-010` **six pani puris** → pani puri × 6 piece

## negation (10)

- [X] `negation-001` **2 roti, no rice** → roti × 2 piece
- [X] `negation-002` **roti nahi khayi, sirf dal** → dal × 1 katori
- [X] `negation-003` **3 roti, sorry 2 roti** → roti × 2 piece
- [X] `negation-004` **chai without sugar** → chai × 1 cup --> chai with and without sugar might have different calories do keep that in check
- [X] `negation-005` **ate 2 samosa, not 3** → samosa × 2 piece
- [X] `negation-006` **dal chawal, but skipped the papad** → dal × 1 katori · rice × 1 plate
- [X] `negation-007` **had paneer, actually it was tofu** → tofu × 1 ?
- [X] `negation-008` **no breakfast today** → ∅ (nothing logged)
- [X] `negation-009` **1 glass milk, oh and 2 biscuits** → milk × 1 glass · biscuit × 2 piece
- [X] `negation-010` **didn't eat dinner** → ∅ (nothing logged)

## staples (10)

- [X] `staples-001` **1 apple** → apple × 1 piece
- [X] `staples-002` **ek glass doodh** → milk × 1 glass
- [X] `staples-003` **katori dahi** → curd × 1 katori
- [X] `staples-004` **2 kele** → banana × 2 piece
- [X] `staples-005` **10 kaju** → cashews × 10 piece
- [X] `staples-006` **1 orange** → orange × 1 piece
- [X] `staples-007` **ek slice tarbooz** → watermelon × 1 slice
- [X] `staples-008` **1 chamach shahad** → honey × 1 ? 1 tablespoon
- [X] `staples-009` **half papaya** → papaya × 0.5 piece
- [ ] `staples-010` **nariyal pani** → coconut water × 1 ? ask back on what quantity

## junk (10)

- [X] `junk-001` **hello** → ∅ (nothing logged)
- [X] `junk-002` **what should I eat today?** → ∅ (nothing logged)
- [X] `junk-003` **1 glass water** → ∅ (nothing logged)
- [X] `junk-004` **test** → ∅ (nothing logged)
- [X] `junk-005` **how many calories in roti?** → ∅ (nothing logged)
- [X] `junk-006` **asdfgh** → ∅ (nothing logged)
- [X] `junk-007` **walked 5 km** → ∅ (nothing logged)
- [X] `junk-008` **took my vitamin D tablet** → ∅ (nothing logged)
- [X] `junk-009` **🙂🙂** → ∅ (nothing logged)
- [X] `junk-010` **slept at 11** → ∅ (nothing logged)

## packaged (6) --> assume smallest packet in market but ask back for confirmation

- [ ] `packaged-001` **1 packet parle g** → parle g × 1 ?
- [ ] `packaged-002` **maggi 2 packet** → maggi × 2 ? 
- [ ] `packaged-003` **1 can coke** → coke × 1 ?
- [ ] `packaged-004` **kurkure small packet** → kurkure × 1 ?
- [ ] `packaged-005` **dairy milk chocolate 1 bar** → dairy milk × 1 ?
- [ ] `packaged-006` **1 bowl cornflakes with milk** → cornflakes × 1 bowl · milk × ? ?
