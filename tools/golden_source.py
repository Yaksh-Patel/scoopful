"""Source of truth for the parser golden set. Follows evals/CONVENTIONS.md.

    python3 -I tools/golden_source.py                  # golden.jsonl; review sheet only if untouched
    python3 -I tools/golden_source.py --merge-review   # also rewrite the review sheet, keeping ticks

Edit rows HERE, never the generated files. Item = (name, quantity, unit, *options).
  quantity:  2        -> stated by the user
             a(1)     -> assumed default (no amount given)
             v(1)     -> vague but countable ("a handful")
             None     -> vague, value not scored ("some", "with milk")
  unit None  -> not scored
  options:   a list of extra accepted names, and/or {'sugar': 'none' | 'less' | 'extra'}
"""
import json, os, sys
from collections import Counter

UNITS = {'piece', 'katori', 'bowl', 'plate', 'glass', 'cup', 'slice',
         'tablespoon', 'teaspoon', 'gram', 'millilitre', 'handful', 'packet', 'egg'}
SUGAR = {'none', 'less', 'extra'}


class a(float):
    """An assumed default quantity — the user didn't say how much."""


class v(float):
    """A vague but countable quantity — e.g. one handful."""

# Equally-correct names for a canonical name. Applied to every row automatically.
ALIASES = {
    'roti': ['chapati', 'chapatti', 'phulka', 'fulka'],
    'paratha': ['parantha', 'parathe'], 'aloo paratha': ['aloo parantha', 'potato paratha'],
    'dal': ['daal', 'dhal', 'dahl', 'lentils', 'lentil curry'],
    'dal tadka': ['daal tadka', 'tadka dal', 'dal tarka', 'dal fry'],
    'dal makhani': ['daal makhani'], 'moong dal': ['moong daal'],
    'sabzi': ['sabji', 'subzi', 'vegetable curry', 'mixed vegetable', 'vegetables'],
    'aloo sabzi': ['aloo ki sabzi', 'potato curry', 'potato sabzi', 'aloo'],
    'bhindi sabzi': ['bhindi', 'bhindi ki sabzi', 'okra', 'lady finger'],
    'aloo gobhi': ['aloo gobi'],
    'rice': ['chawal', 'plain rice', 'boiled rice', 'steamed rice'],
    'jeera rice': ['cumin rice'],
    'curd': ['dahi', 'yogurt', 'yoghurt', 'plain curd'],
    'milk': ['doodh', 'dudh'], 'chai': ['tea', 'masala chai', 'kulhad chai', 'cutting chai'],
    'coffee': [], 'filter coffee': ['coffee'], 'black coffee': ['coffee'],
    'green tea': ['tea'], 'cold coffee': ['iced coffee'],
    'egg': ['anda', 'ande', 'eggs', 'boiled egg'], 'boiled egg': ['egg', 'anda', 'ubla anda'],
    'omelette': ['omelet', 'masala omelette', 'anda omelette'],
    'banana': ['kela', 'kele'], 'apple': ['seb'], 'orange': ['santra'], 'papaya': ['papita'],
    'grapes': ['angoor', 'grape'], 'watermelon': ['tarbooz'], 'cashews': ['kaju', 'cashew'],
    'almonds': ['badam', 'almond'], 'walnuts': ['akhrot', 'walnut'],
    'peanuts': ['moongphali', 'groundnuts', 'peanut'],
    'coconut water': ['nariyal pani', 'nariyal paani'], 'honey': ['shahad'],
    'rajma': ['rajmah', 'kidney beans', 'rajma curry'],
    'chole': ['chhole', 'chana', 'chana masala', 'chickpea curry', 'chickpeas'],
    'paneer': ['paneer curry', 'paneer sabzi'],
    'paneer butter masala': ['paneer makhani', 'butter paneer'],
    'dosa': ['plain dosa', 'dosai'], 'idli': ['idly'], 'vada': ['wada', 'medu vada'],
    'sambar': ['sambhar'], 'coconut chutney': ['chutney', 'nariyal chutney'],
    'green chutney': ['hari chutney', 'chutney', 'pudina chutney'], 'chutney': ['coconut chutney'],
    'pickle': ['achar', 'achaar'], 'poha': [], 'upma': ['rava upma', 'suji upma'],
    'khichdi': ['khichri', 'khichadi'], 'biryani': ['biriyani', 'veg biryani', 'chicken biryani'],
    'veg biryani': ['vegetable biryani', 'biryani'], 'chicken biryani': ['biryani'],
    'samosa': ['samose'], 'ladoo': ['laddu', 'laddoo'], 'gulab jamun': [], 'jalebi': [],
    'lassi': ['sweet lassi'], 'mango lassi': ['lassi'], 'chaas': ['buttermilk', 'chhaas'],
    'mango shake': ['mango milkshake', 'mango smoothie'], 'naan': [], 'butter naan': ['naan'],
    'puri': ['poori'], 'bhatura': ['bhature'], 'chole bhature': ['chole bhatura'],
    'bread': ['white bread', 'double roti'], 'toast': ['bread', 'toasted bread'],
    'biscuit': ['biscuits', 'cookie'], 'maggi': ['instant noodles', 'noodles', 'maggi noodles'],
    'momos': ['momo', 'dumplings'], 'pani puri': ['golgappa', 'puchka'],
    'haldi doodh': ['turmeric milk', 'haldi milk', 'milk'], 'oats': ['oatmeal', 'porridge'],
    'chicken curry': [], 'fish curry': [], 'egg curry': ['anda curry'],
    'kheer': [], 'halwa': ['sooji halwa'], 'raita': [], 'kadhi': [], 'papad': [],
    'salad': ['green salad'], 'sprouts salad': ['sprouts', 'sprout salad'],
    'grilled chicken': ['chicken breast', 'chicken', 'grilled chicken breast'], 'chicken breast': ['grilled chicken', 'chicken'],
    'curd rice': ['dahi chawal'], 'sambar rice': [], 'coke': ['cola', 'coca cola'],
    'protein shake': ['whey protein shake'], 'paneer tikka': [], 'palak paneer': [],
    'matar paneer': [], 'tofu': [], 'rusk': ['toast rusk'], 'parle g': ['parle-g', 'biscuit'],
    'dairy milk': ['chocolate', 'dairy milk chocolate'], 'cornflakes': ['corn flakes'],
    # fresh-set foods (added 2026-10-15 with the fresh rows, before any run)
    'thepla': ['methi thepla'], 'chunda': ['mango pickle', 'pickle', 'aam chunda'],
    'misal pav': ['misal', 'misal paav'], 'dhokla': ['khaman dhokla', 'khaman'], 'vada pav': ['wada pav', 'vadapav'],
    'sabudana khichdi': ['sago khichdi', 'sabudana'], 'pongal': ['ven pongal'], 'rasgulla': ['rasgola', 'rosogolla'],
    'kulfi': [], 'litti': ['litti chokha'], 'chokha': ['baingan chokha'], 'masala oats': ['oats'],
    'aloo matar': ['matar aloo', 'aloo matar sabzi'], 'nimbu pani': ['lemonade', 'lemon water', 'shikanji', 'nimbu paani'],
    'khakhra': ['khakra'], 'baati': ['bati'], 'paneer paratha': ['paneer parantha'], 'chicken tikka': [],
    'fish fry': ['fried fish'], 'tomato soup': ['soup'], 'sprouts chaat': ['sprouts', 'chaat', 'sprout chaat'],
    'badam milk': ['almond milk', 'badam doodh'], 'chowmein': ['chow mein', 'noodles', 'hakka noodles'],
    'veg sandwich': ['sandwich'], 'sev': [], 'jalebi': [],
}

ROWS = []


def R(cat, text, *items, alt=None):
    ROWS.append((cat, text, list(items), alt))


# --- english -------------------------------------------------------------------------------
R('english', 'I had 2 rotis and a bowl of dal', ('roti', 2, 'piece'), ('dal', 1, 'bowl'))
R('english', 'one plate of rice with dal', ('rice', 1, 'plate'), ('dal', a(1), 'katori'))
R('english', 'I had 3 idlis with sambar', ('idli', 3, 'piece'), ('sambar', a(1), 'katori'))
R('english', 'a glass of milk', ('milk', 1, 'glass'))
R('english', 'two boiled eggs', ('boiled egg', 2, 'piece'))
R('english', 'masala dosa with coconut chutney', ('masala dosa', a(1), 'piece'), ('coconut chutney', a(1), 'katori'))
R('english', 'a bowl of poha', ('poha', 1, 'bowl'))
R('english', 'one banana and an apple', ('banana', 1, 'piece'), ('apple', 1, 'piece'))
R('english', 'cup of tea with two biscuits', ('chai', 1, 'cup'), ('biscuit', 2, 'piece'))
R('english', 'aloo paratha with curd', ('aloo paratha', a(1), 'piece'), ('curd', a(1), 'katori'))
R('english', 'chicken biryani, one plate', ('chicken biryani', 1, 'plate'))
R('english', 'three chapatis, paneer butter masala and salad', ('roti', 3, 'piece'), ('paneer butter masala', a(1), 'katori'), ('salad', a(1), 'bowl'))
R('english', 'a small bowl of curd rice', ('curd rice', 1, 'katori'))
R('english', '2 samosas', ('samosa', 2, 'piece'))
R('english', 'half a plate of chole bhature', ('chole bhature', 0.5, 'plate'))
R('english', 'rajma with rice', ('rajma', a(1), 'katori'), ('rice', a(1), 'plate'))
R('english', 'a glass of mango lassi', ('mango lassi', 1, 'glass'))
R('english', '200 grams of paneer tikka', ('paneer tikka', 200, 'gram'))
R('english', 'one masala omelette and two slices of bread', ('omelette', a(2), 'egg'), ('bread', 2, 'slice'))
R('english', 'a bowl of oats with milk', ('oats', 1, 'bowl'), ('milk', None, None))
R('english', '4 pieces of gulab jamun', ('gulab jamun', 4, 'piece'))
R('english', 'a cup of black coffee', ('black coffee', 1, 'cup'))
R('english', 'dal makhani and two butter naan', ('dal makhani', a(1), 'katori'), ('butter naan', 2, 'piece'))
R('english', 'grilled chicken breast 150 g', ('grilled chicken', 150, 'gram'))
R('english', 'a handful of almonds', ('almonds', v(1), 'handful'))

# --- hinglish ------------------------------------------------------------------------------
R('hinglish', '2 roti aur dal', ('roti', 2, 'piece'), ('dal', a(1), 'katori'))
R('hinglish', 'ek plate chawal aur rajma', ('rice', 1, 'plate'), ('rajma', a(1), 'katori'))
R('hinglish', 'aaj lunch mein 3 chapati, bhindi ki sabzi aur dahi', ('roti', 3, 'piece'), ('bhindi sabzi', a(1), 'katori'), ('curd', a(1), 'katori'))
R('hinglish', 'breakfast: 2 aloo paratha with butter', ('aloo paratha', 2, 'piece'), ('butter', None, None))
R('hinglish', 'ek katori dal tadka aur 2 roti', ('dal tadka', 1, 'katori'), ('roti', 2, 'piece'))
R('hinglish', 'chai aur 2 biscuit', ('chai', a(1), 'cup'), ('biscuit', 2, 'piece'))
R('hinglish', '1 bowl maggi', ('maggi', 1, 'bowl'))
R('hinglish', 'do idli ek vada sambar ke saath', ('idli', 2, 'piece'), ('vada', 1, 'piece'), ('sambar', a(1), 'katori'))
R('hinglish', 'poha with chai', ('poha', a(1), 'plate'), ('chai', a(1), 'cup'))
R('hinglish', 'dinner mein khichdi aur papad', ('khichdi', a(1), 'plate'), ('papad', a(1), 'piece'))
R('hinglish', 'ek glass doodh haldi wala', ('haldi doodh', 1, 'glass'))
R('hinglish', '2 boiled egg aur toast', ('boiled egg', 2, 'piece'), ('toast', a(1), 'slice'))
R('hinglish', 'paneer butter masala with 2 naan', ('paneer butter masala', a(1), 'katori'), ('naan', 2, 'piece'))
R('hinglish', 'chole bhature ek plate', ('chole bhature', 1, 'plate'))
R('hinglish', '3 puri aur aloo sabzi', ('puri', 3, 'piece'), ('aloo sabzi', a(1), 'katori'))
R('hinglish', 'masala dosa aur filter coffee', ('masala dosa', a(1), 'piece'), ('filter coffee', a(1), 'cup'))
R('hinglish', 'ek plate veg biryani with raita', ('veg biryani', 1, 'plate'), ('raita', a(1), 'katori'))
R('hinglish', 'evening snack: 2 samosa aur chai', ('samosa', 2, 'piece'), ('chai', a(1), 'cup'))
R('hinglish', 'half plate pav bhaji', ('pav bhaji', 0.5, 'plate'))
R('hinglish', 'kadhi chawal', ('kadhi', a(1), 'katori'), ('rice', a(1), 'plate'))
R('hinglish', 'dal chawal and salad', ('dal', a(1), 'katori'), ('rice', a(1), 'plate'), ('salad', a(1), 'bowl'))
R('hinglish', 'ek banana aur 10 badam', ('banana', 1, 'piece'), ('almonds', 10, 'piece'))
R('hinglish', '2 slice bread with peanut butter', ('bread', 2, 'slice'), ('peanut butter', None, None))
R('hinglish', 'upma aur coconut chutney', ('upma', a(1), 'plate'), ('coconut chutney', a(1), 'katori'))
R('hinglish', 'lassi ek glass', ('lassi', 1, 'glass'))
R('hinglish', '2 gulab jamun after dinner', ('gulab jamun', 2, 'piece'))
R('hinglish', 'aloo tikki 2 piece', ('aloo tikki', 2, 'piece', ['tikki']))
R('hinglish', 'fish curry rice', ('fish curry', a(1), 'katori'), ('rice', a(1), 'plate'))
R('hinglish', 'ek omelette 2 ande ka', ('omelette', 2, 'egg'))
R('hinglish', 'sprouts salad ek bowl', ('sprouts salad', 1, 'bowl'))
R('hinglish', 'matar paneer aur jeera rice', ('matar paneer', a(1), 'katori'), ('jeera rice', a(1), 'plate'))
R('hinglish', 'chicken curry with 3 roti', ('chicken curry', a(1), 'katori'), ('roti', 3, 'piece'))
R('hinglish', 'ek kulhad chai', ('chai', 1, 'cup'))
R('hinglish', '2 ladoo aur 1 glass doodh', ('ladoo', 2, 'piece'), ('milk', 1, 'glass'))
R('hinglish', 'pani puri 6 piece', ('pani puri', 6, 'piece'))
R('hinglish', '1 plate momos', ('momos', 1, 'plate'))
R('hinglish', 'sambar rice ek plate', ('sambar rice', 1, 'plate'), alt=[[('sambar', a(1), 'katori'), ('rice', a(1), 'plate')]])
R('hinglish', 'thali: 2 roti, dal, sabzi, chawal, dahi', ('roti', 2, 'piece'), ('dal', a(1), 'katori'), ('sabzi', a(1), 'katori'), ('rice', a(1), 'plate'), ('curd', a(1), 'katori'))
R('hinglish', 'green tea, no sugar', ('green tea', a(1), 'cup', {'sugar': 'none'}))
R('hinglish', 'ek mango shake', ('mango shake', 1, 'glass'))

# --- hindi (romanised sentences) -----------------------------------------------------------
R('hindi', 'maine do roti aur ek katori dal khayi', ('roti', 2, 'piece'), ('dal', 1, 'katori'))
R('hindi', 'subah ek kap chai pi', ('chai', 1, 'cup'))
R('hindi', 'dopahar ko chawal aur rajma khaya', ('rice', a(1), 'plate'), ('rajma', a(1), 'katori'))
R('hindi', 'raat ko teen roti aur aloo gobhi', ('roti', 3, 'piece'), ('aloo gobhi', a(1), 'katori'))
R('hindi', 'ek gilaas doodh piya', ('milk', 1, 'glass'))
R('hindi', 'char idli aur sambar', ('idli', 4, 'piece'), ('sambar', a(1), 'katori'))
R('hindi', 'do kele khaye', ('banana', 2, 'piece'))
R('hindi', 'ek plate poha khaya nashte mein', ('poha', 1, 'plate'))
R('hindi', 'paanch badam aur ek seb', ('almonds', 5, 'piece'), ('apple', 1, 'piece'))
R('hindi', 'do paratha dahi ke saath', ('paratha', 2, 'piece'), ('curd', a(1), 'katori'))
R('hindi', 'ek katori kheer', ('kheer', 1, 'katori'))
R('hindi', 'teen puri aur halwa', ('puri', 3, 'piece'), ('halwa', a(1), 'katori'))
R('hindi', 'ek gilas lassi', ('lassi', 1, 'glass'))
R('hindi', 'do samose aur hari chutney', ('samosa', 2, 'piece'), ('green chutney', a(1), 'tablespoon'))
R('hindi', 'ek plate biryani', ('biryani', 1, 'plate'))
R('hindi', 'nashte mein do anda', ('egg', 2, 'piece'))
R('hindi', 'ek katori moong dal', ('moong dal', 1, 'katori'))
R('hindi', 'sham ko ek kap coffee', ('coffee', 1, 'cup'))
R('hindi', 'teen chapati aur palak paneer', ('roti', 3, 'piece'), ('palak paneer', a(1), 'katori'))
R('hindi', 'ek nariyal pani', ('coconut water', 1, 'piece'))

# --- fractions and number words ------------------------------------------------------------
R('fractions', 'aadha katori dal', ('dal', 0.5, 'katori'))
R('fractions', 'dedh roti', ('roti', 1.5, 'piece'))
R('fractions', 'dhai roti aur sabzi', ('roti', 2.5, 'piece'), ('sabzi', a(1), 'katori'))
R('fractions', 'paune do glass doodh', ('milk', 1.75, 'glass'))
R('fractions', 'sawa katori chawal', ('rice', 1.25, 'katori'))
R('fractions', 'sawa do roti', ('roti', 2.25, 'piece'))
R('fractions', 'half glass juice', ('juice', 0.5, 'glass'))
R('fractions', 'one and a half plates of biryani', ('biryani', 1.5, 'plate'))
R('fractions', 'aadhi plate chole bhature', ('chole bhature', 0.5, 'plate'))
R('fractions', '1/2 cup oats', ('oats', 0.5, 'cup'))
R('fractions', '2.5 roti', ('roti', 2.5, 'piece'))
R('fractions', 'teen-chaar biscuit', ('biscuit', a(3.5), 'piece'))
R('fractions', 'quarter plate rice', ('rice', 0.25, 'plate'))
R('fractions', 'ek-do idli', ('idli', a(1.5), 'piece'))
R('fractions', 'aadha kela', ('banana', 0.5, 'piece'))
R('fractions', 'dedh katori rajma', ('rajma', 1.5, 'katori'))
R('fractions', 'paune glass lassi', ('lassi', 0.75, 'glass'))
R('fractions', 'double roti 2 slice', ('bread', 2, 'slice'))
R('fractions', 'two and half chapatis', ('roti', 2.5, 'piece'))
R('fractions', 'teen chauthai katori dal', ('dal', 0.75, 'katori'))

# --- explicit measures ---------------------------------------------------------------------
R('measures', '200g paneer', ('paneer', 200, 'gram'))
R('measures', '300 ml milk', ('milk', 300, 'millilitre'))
R('measures', '1 tbsp ghee', ('ghee', 1, 'tablespoon'))
R('measures', '2 teaspoon sugar in chai', ('sugar', 2, 'teaspoon'), ('chai', a(1), 'cup', {'sugar': 'none'}))
R('measures', '100 gram rice', ('rice', 100, 'gram'))
R('measures', '250ml lassi', ('lassi', 250, 'millilitre'))
R('measures', '50 grams almonds', ('almonds', 50, 'gram'))
R('measures', '2 chammach ghee', ('ghee', 2, 'tablespoon'))
R('measures', '1 tsp honey', ('honey', 1, 'teaspoon'))
R('measures', '150 g chicken breast', ('chicken breast', 150, 'gram'))
R('measures', '500ml coconut water', ('coconut water', 500, 'millilitre'))
R('measures', 'half kg watermelon', ('watermelon', 500, 'gram'))
R('measures', '1 litre buttermilk', ('chaas', 1000, 'millilitre'))
R('measures', '3 tablespoon peanut butter', ('peanut butter', 3, 'tablespoon'))
R('measures', '80 gm oats', ('oats', 80, 'gram'))

# --- implicit units ------------------------------------------------------------------------
R('implicit', 'dal', ('dal', a(1), 'katori'))
R('implicit', 'roti', ('roti', a(1), 'piece'))
R('implicit', 'chai', ('chai', a(1), 'cup'))
R('implicit', 'biryani', ('biryani', a(1), 'plate'))
R('implicit', 'milk', ('milk', a(1), 'glass'))
R('implicit', 'apple', ('apple', a(1), 'piece'))
R('implicit', 'rajma chawal', ('rajma', a(1), 'katori'), ('rice', a(1), 'plate'))
R('implicit', '2 dosa', ('dosa', 2, 'piece'))
R('implicit', 'curd', ('curd', a(1), 'katori'))
R('implicit', 'samosa', ('samosa', a(1), 'piece'))
R('implicit', '3 paratha', ('paratha', 3, 'piece'))
R('implicit', 'maggi', ('maggi', a(1), 'bowl'))
R('implicit', 'kheer', ('kheer', a(1), 'katori'))
R('implicit', 'lassi', ('lassi', a(1), 'glass'))
R('implicit', 'poha', ('poha', a(1), 'plate'))

# --- many items ----------------------------------------------------------------------------
R('multi', '2 roti, dal, bhindi, salad aur dahi', ('roti', 2, 'piece'), ('dal', a(1), 'katori'), ('bhindi sabzi', a(1), 'katori'), ('salad', a(1), 'bowl'), ('curd', a(1), 'katori'))
R('multi', 'breakfast: 2 eggs, 2 toast, 1 banana, black coffee', ('egg', 2, 'piece'), ('toast', 2, 'slice'), ('banana', 1, 'piece'), ('black coffee', a(1), 'cup'))
R('multi', 'idli 3, vada 1, sambar, chutney, filter coffee', ('idli', 3, 'piece'), ('vada', 1, 'piece'), ('sambar', a(1), 'katori'), ('chutney', a(1), 'katori'), ('filter coffee', a(1), 'cup'))
R('multi', 'lunch was 3 roti, paneer, dal makhani, jeera rice and raita', ('roti', 3, 'piece'), ('paneer', a(1), 'katori'), ('dal makhani', a(1), 'katori'), ('jeera rice', a(1), 'plate'), ('raita', a(1), 'katori'))
R('multi', 'chai, 2 rusk, 1 apple, handful of peanuts', ('chai', a(1), 'cup'), ('rusk', 2, 'piece'), ('apple', 1, 'piece'), ('peanuts', v(1), 'handful'))
R('multi', 'poha, ek kela, aur ek glass doodh', ('poha', a(1), 'plate'), ('banana', 1, 'piece'), ('milk', 1, 'glass'))
R('multi', '2 paratha, achar, dahi, chai', ('paratha', 2, 'piece'), ('pickle', a(1), 'teaspoon'), ('curd', a(1), 'katori'), ('chai', a(1), 'cup'))
R('multi', 'dinner: 2 roti, chicken curry, salad, 1 gulab jamun', ('roti', 2, 'piece'), ('chicken curry', a(1), 'katori'), ('salad', a(1), 'bowl'), ('gulab jamun', 1, 'piece'))
R('multi', 'rice, sambar, rasam, papad, curd', ('rice', a(1), 'plate'), ('sambar', a(1), 'katori'), ('rasam', a(1), 'katori'), ('papad', a(1), 'piece'), ('curd', a(1), 'katori'))
R('multi', 'oats, 5 almonds, 2 walnuts, green tea', ('oats', a(1), 'bowl'), ('almonds', 5, 'piece'), ('walnuts', 2, 'piece'), ('green tea', a(1), 'cup'))
R('multi', '3 puri, chole, halwa aur lassi', ('puri', 3, 'piece'), ('chole', a(1), 'katori'), ('halwa', a(1), 'katori'), ('lassi', a(1), 'glass'))
R('multi', 'veg sandwich, french fries, cold coffee', ('veg sandwich', a(1), 'piece', ['sandwich']), ('french fries', a(1), 'plate', ['fries']), ('cold coffee', a(1), 'glass'))
R('multi', 'ek plate rajma chawal, raita aur salad', ('rajma', a(1), 'katori'), ('rice', a(1), 'plate'), ('raita', a(1), 'katori'), ('salad', a(1), 'bowl'))
R('multi', '2 dosa, sambar, 2 idli, coffee', ('dosa', 2, 'piece'), ('sambar', a(1), 'katori'), ('idli', 2, 'piece'), ('coffee', a(1), 'cup'))
R('multi', 'maggi, 1 boiled egg, chai', ('maggi', a(1), 'bowl'), ('boiled egg', 1, 'piece'), ('chai', a(1), 'cup'))
R('multi', 'chicken biryani, raita, mirchi ka salan, 1 coke', ('chicken biryani', a(1), 'plate'), ('raita', a(1), 'katori'), ('mirchi ka salan', a(1), 'katori'), ('coke', 1, None))
R('multi', 'fruit bowl: apple, banana, papaya, grapes', ('apple', None, None), ('banana', None, None), ('papaya', None, None), ('grapes', None, None))
R('multi', '2 aloo paratha, 1 katori dahi, achar, 1 glass lassi', ('aloo paratha', 2, 'piece'), ('curd', 1, 'katori'), ('pickle', a(1), 'teaspoon'), ('lassi', 1, 'glass'))
R('multi', 'khichdi, kadhi, papad, ghee 1 chammach', ('khichdi', a(1), 'plate'), ('kadhi', a(1), 'katori'), ('papad', a(1), 'piece'), ('ghee', 1, 'tablespoon'))
R('multi', 'upma, coconut chutney, banana, chai', ('upma', a(1), 'plate'), ('coconut chutney', a(1), 'katori'), ('banana', a(1), 'piece'), ('chai', a(1), 'cup'))

# --- combos: split vs single ---------------------------------------------------------------
R('combos', 'dal chawal', ('dal', a(1), 'katori'), ('rice', a(1), 'plate'))
R('combos', 'rajma chawal ek plate', ('rajma', a(1), 'katori'), ('rice', a(1), 'plate'))
R('combos', 'chole chawal', ('chole', a(1), 'katori'), ('rice', a(1), 'plate'))
R('combos', 'puri sabzi', ('puri', None, 'piece'), ('sabzi', a(1), 'katori'))
R('combos', 'curd rice', ('curd rice', a(1), 'plate'))
R('combos', 'chole bhature', ('chole bhature', a(1), 'plate'))
R('combos', 'pav bhaji', ('pav bhaji', a(1), 'plate'))
R('combos', 'sambar rice', ('sambar rice', a(1), 'plate'), alt=[[('sambar', a(1), 'katori'), ('rice', a(1), 'plate')]])
R('combos', 'roti sabzi', ('roti', None, 'piece'), ('sabzi', a(1), 'katori'))
R('combos', 'dal roti', ('dal', a(1), 'katori'), ('roti', None, 'piece'))
R('combos', 'masala dosa', ('masala dosa', a(1), 'piece'))
R('combos', 'egg fried rice', ('egg fried rice', a(1), 'plate', ['fried rice']))

# --- surrounding noise ---------------------------------------------------------------------
R('noise', 'for breakfast today I had 2 idlis', ('idli', 2, 'piece'))
R('noise', 'lunch @1pm: dal rice', ('dal', a(1), 'katori'), ('rice', a(1), 'plate'))
R('noise', 'just had a cup of chai, feeling sleepy', ('chai', 1, 'cup'))
R('noise', 'mom made aloo paratha, I ate 2', ('aloo paratha', 2, 'piece'))
R('noise', 'at office canteen - 1 plate veg pulao', ('veg pulao', 1, 'plate', ['pulao']))
R('noise', 'yesterday dinner 3 roti and paneer', ('roti', 3, 'piece'), ('paneer', a(1), 'katori'))
R('noise', 'post workout: 1 banana and a protein shake', ('banana', 1, 'piece'), ('protein shake', a(1), 'glass'))
# 2026-10-28, from the phone: Flash-Lite read protein powder as a supplement and dropped the whole meal (prompt c2).
R('noise', 'I had 30 g of leanfit company protien powder and 1 cup of 2% fat milk',
  ('leanfit protein powder', 30, 'gram', ['protein powder', 'leanfit company protein powder', 'leanfit company protien powder', 'protien powder']),
  ('milk', 1, 'cup', ['2% fat milk', '2% milk', 'toned milk']))
R('noise', 'took my vitamin D tablet and 2 roti', ('roti', 2, 'piece'))
R('noise', 'snack time!! 2 samosa 🙂', ('samosa', 2, 'piece'))
R('noise', 'had chai twice today', ('chai', 2, 'cup'))
R('noise', 'skipped lunch, only had an apple', ('apple', 1, 'piece'))
R('noise', 'around 4pm ate some bhel puri', ('bhel puri', None, 'plate', ['bhel']))
R('noise', 'Breakfast - poha. Lunch - dal chawal. Dinner - 2 roti sabzi', ('poha', a(1), 'plate'), ('dal', a(1), 'katori'), ('rice', a(1), 'plate'), ('roti', 2, 'piece'), ('sabzi', a(1), 'katori'))

# --- typos ---------------------------------------------------------------------------------
R('typos', '2 chapatti and daal', ('roti', 2, 'piece'), ('dal', a(1), 'katori'))
R('typos', 'panner butter masala', ('paneer butter masala', a(1), 'katori'))
R('typos', '3 idly', ('idli', 3, 'piece'))
R('typos', 'biriyani', ('biryani', a(1), 'plate'))
R('typos', '1 glas milk', ('milk', 1, 'glass'))
R('typos', 'samosaa 2', ('samosa', 2, 'piece'))
R('typos', 'dosai 2', ('dosa', 2, 'piece'))
R('typos', 'chiken curry with rice', ('chicken curry', a(1), 'katori'), ('rice', a(1), 'plate'))
R('typos', 'omlet', ('omelette', a(2), 'egg'))
R('typos', 'rajmah chawal', ('rajma', a(1), 'katori'), ('rice', a(1), 'plate'))
R('typos', 'gulab jamon 2', ('gulab jamun', 2, 'piece'))
R('typos', '2 parathe', ('paratha', 2, 'piece'))

# --- plurals and counting words ------------------------------------------------------------
R('counts', 'a couple of rotis', ('roti', 2, 'piece'))
R('counts', 'a dozen grapes', ('grapes', 12, 'piece'))
R('counts', 'few biscuits', ('biscuit', None, 'piece'))
R('counts', 'a pair of samosas', ('samosa', 2, 'piece'))
R('counts', '3 rotis', ('roti', 3, 'piece'))
R('counts', 'two idlis and one vada', ('idli', 2, 'piece'), ('vada', 1, 'piece'))
R('counts', '5 jalebis', ('jalebi', 5, 'piece'))
R('counts', '4 slices of pizza', ('pizza', 4, 'slice'))
R('counts', '2 ladoos', ('ladoo', 2, 'piece'))
R('counts', 'six pani puris', ('pani puri', 6, 'piece'))

# --- negation and correction ---------------------------------------------------------------
R('negation', '2 roti, no rice', ('roti', 2, 'piece'))
R('negation', 'roti nahi khayi, sirf dal', ('dal', a(1), 'katori'))
R('negation', '3 roti, sorry 2 roti', ('roti', 2, 'piece'))
R('negation', 'chai without sugar', ('chai', a(1), 'cup', {'sugar': 'none'}))
R('negation', 'ate 2 samosa, not 3', ('samosa', 2, 'piece'))
R('negation', 'dal chawal, but skipped the papad', ('dal', a(1), 'katori'), ('rice', a(1), 'plate'))
R('negation', 'had paneer, actually it was tofu', ('tofu', a(1), 'katori'))
R('negation', 'no breakfast today')
R('negation', '1 glass milk, oh and 2 biscuits', ('milk', 1, 'glass'), ('biscuit', 2, 'piece'))
R('negation', "didn't eat dinner")

# --- plain staples (the USDA additions) ----------------------------------------------------
R('staples', '1 apple', ('apple', 1, 'piece'))
R('staples', 'ek glass doodh', ('milk', 1, 'glass'))
R('staples', 'katori dahi', ('curd', 1, 'katori'))
R('staples', '2 kele', ('banana', 2, 'piece'))
R('staples', '10 kaju', ('cashews', 10, 'piece'))
R('staples', '1 orange', ('orange', 1, 'piece'))
R('staples', 'ek slice tarbooz', ('watermelon', 1, 'slice'))
R('staples', '1 chamach shahad', ('honey', 1, 'tablespoon'))
R('staples', 'half papaya', ('papaya', 0.5, 'piece'))
R('staples', 'nariyal pani', ('coconut water', v(1), 'piece'))

# --- not a food log ------------------------------------------------------------------------
R('junk', 'hello')
R('junk', 'what should I eat today?')
R('junk', '1 glass water')
R('junk', 'test')
R('junk', 'how many calories in roti?')
R('junk', 'asdfgh')
R('junk', 'walked 5 km')
R('junk', 'took my vitamin D tablet')
R('junk', '🙂🙂')
R('junk', 'slept at 11')

# --- packaged and odd units ----------------------------------------------------------------
R('packaged', '1 packet parle g', ('parle g', 1, 'packet'))
R('packaged', 'maggi 2 packet', ('maggi', 2, 'packet'))
R('packaged', '1 can coke', ('coke', 1, None))
R('packaged', 'kurkure small packet', ('kurkure', 1, 'packet'))
R('packaged', 'dairy milk chocolate 1 bar', ('dairy milk', 1, None))
R('packaged', '1 bowl cornflakes with milk', ('cornflakes', 1, 'bowl'), ('milk', None, None))


# --- dev subset ------------------------------------------------------------------------------
# ~45 rows for fast iteration (~5 min on device instead of ~30). Deliberately loaded with the
# failure modes we're working on, so it is NOT a fair sample — the remaining rows are the
# holdout, and full runs report both, so a prompt that only fixes the dev rows gets caught.
DEV_FORCED = {
    'negation-003', 'negation-004', 'negation-007', 'negation-008',          # corrections, negation
    'hinglish-014', 'combos-007', 'hinglish-011', 'hinglish-029',            # named dishes whole
    'fractions-003', 'fractions-018', 'fractions-012', 'fractions-004',      # dhai, double roti, ranges
    'measures-004', 'hinglish-039', 'measures-013',                          # sugar, large ml
    'junk-001', 'junk-003', 'junk-005', 'junk-008',                          # not a food log
    'english-025', 'counts-003', 'noise-011',                                # vague portions
    'multi-001', 'multi-007', 'hinglish-038', 'implicit-001', 'implicit-003',
    'packaged-002',
}
DEV_PER_CATEGORY = 2  # topped up with stable pseudo-random rows so every category is represented


def dev_ids(rows):
    import hashlib
    chosen = set(DEV_FORCED)
    by_cat = {}
    for row in rows:
        by_cat.setdefault(row['category'], []).append(row['id'])
    for cat, ids in by_cat.items():
        if cat == 'fresh':
            continue  # out-of-sample rows never join the tuning subset
        have = sum(1 for i in ids if i in chosen)
        ranked = sorted((i for i in ids if i not in chosen),
                        key=lambda i: hashlib.sha1(i.encode()).hexdigest())
        chosen.update(ranked[:max(0, DEV_PER_CATEGORY - have)])
    return chosen


# --- fresh: out-of-sample test (written 2026-10-15 BEFORE any variant ran on them) ----------
# New foods and phrasings that appear nowhere else. NEVER tune a rule on these: once their
# failures have been looked at, they stop being unseen. Kept out of the dev subset.
R('fresh', '2 thepla aur chunda', ('thepla', 2, 'piece'), ('chunda', a(1), 'teaspoon'))
R('fresh', 'ek plate misal pav', ('misal pav', 1, 'plate'))
R('fresh', '3 dhokla', ('dhokla', 3, 'piece'))
R('fresh', 'vada pav 2', ('vada pav', 2, 'piece'))
R('fresh', 'ek katori sabudana khichdi', ('sabudana khichdi', 1, 'katori'))
R('fresh', 'pongal aur coconut chutney', ('pongal', a(1), 'plate'), ('coconut chutney', a(1), 'katori'))
R('fresh', '4 rasgulla', ('rasgulla', 4, 'piece'))
R('fresh', 'ek kulfi', ('kulfi', 1, 'piece'))
R('fresh', 'litti chokha', ('litti', None, 'piece'), ('chokha', a(1), 'katori'))
R('fresh', 'masala oats ek bowl', ('masala oats', 1, 'bowl'))
R('fresh', '200 ml chaas', ('chaas', 200, 'millilitre'))
R('fresh', 'teen roti, aloo matar aur thoda raita', ('roti', 3, 'piece'), ('aloo matar', a(1), 'katori'), ('raita', None, 'katori'))
R('fresh', 'saat badam', ('almonds', 7, 'piece'))
R('fresh', 'nimbu pani ek glass', ('nimbu pani', 1, 'glass'))
R('fresh', 'coffee without sugar aur 2 khakhra', ('coffee', a(1), 'cup', {'sugar': 'none'}), ('khakhra', 2, 'piece'))
R('fresh', 'kam cheeni wali chai', ('chai', a(1), 'cup', {'sugar': 'less'}))
R('fresh', 'dal baati 2', ('dal', a(1), 'katori'), ('baati', 2, 'piece'))
R('fresh', 'skipped dinner, just had green tea', ('green tea', a(1), 'cup'))
R('fresh', 'aaj kuch nahi khaya')
R('fresh', 'good morning')
R('fresh', 'kitni calories hai dosa mein')
R('fresh', '2 tablet crocin')
R('fresh', '1 bottle water')
R('fresh', 'paneer paratha 2, dahi', ('paneer paratha', 2, 'piece'), ('curd', a(1), 'katori'))
R('fresh', 'half kg grapes', ('grapes', 500, 'gram'))
R('fresh', '1.5 cup rice', ('rice', 1.5, 'cup'))
R('fresh', 'chicken tikka 6 pcs', ('chicken tikka', 6, 'piece'))
R('fresh', 'fish fry aur chawal', ('fish fry', a(1), None), ('rice', a(1), 'plate'))
R('fresh', 'ek bowl tomato soup', ('tomato soup', 1, 'bowl'))
R('fresh', 'sprouts chaat', ('sprouts chaat', a(1), None))
R('fresh', '4 idli, sorry 3 idli', ('idli', 3, 'piece'))
R('fresh', 'rajma chawal, no raita', ('rajma', a(1), 'katori'), ('rice', a(1), 'plate'))
R('fresh', 'ek glass badam milk', ('badam milk', 1, 'glass'))
R('fresh', '2 boiled eggs aur black coffee', ('boiled egg', 2, 'piece'), ('black coffee', a(1), 'cup'))
R('fresh', 'veg sandwich and cold coffee', ('veg sandwich', a(1), 'piece'), ('cold coffee', a(1), 'glass'))
R('fresh', 'aadha plate chowmein', ('chowmein', 0.5, 'plate'))
R('fresh', 'do samose aur ek cutting chai', ('samosa', 2, 'piece'), ('chai', 1, 'cup'))
R('fresh', 'upma with some sev', ('upma', a(1), 'plate'), ('sev', None, None))
R('fresh', '3 gulab jamun, 2 jalebi', ('gulab jamun', 3, 'piece'), ('jalebi', 2, 'piece'))
R('fresh', 'dahi chawal ek plate', ('curd rice', 1, 'plate'))


def item(t):
    name, q, unit, *opts = t
    extra = next((o for o in opts if isinstance(o, list)), [])
    mods = next((o for o in opts if isinstance(o, dict)), {})
    if q is None or isinstance(q, v):
        basis = 'vague'
    elif isinstance(q, a):
        basis = 'assumed'
    else:
        basis = 'stated'
    accept = sorted(set(ALIASES.get(name, []) + extra) - {name})
    out = {'name': name, 'quantity': None if q is None else float(q), 'unit': unit,
           'basis': basis, 'accept': accept}
    out.update(mods)
    return out


def fmt(items, plain=False):
    """plain=True reproduces the pre-basis format, used only to carry old review ticks over."""
    if not items:
        return '∅ (nothing logged)'

    def one(i):
        q = '?' if i['quantity'] is None else f"{i['quantity']:g}"
        text = f"{i['name']} × {q} {i['unit'] or '?'}"
        if plain:
            return text
        notes = [i['basis']] if i['basis'] != 'stated' else []
        if i.get('sugar'):
            notes.append(f"sugar: {i['sugar']}")
        return text + (f" ({', '.join(notes)})" if notes else '')

    return ' · '.join(one(i) for i in items)


def previous_ticks(path):
    """id -> the expectation text the reviewer ticked, from an existing review sheet."""
    ticked = {}
    if not os.path.exists(path):
        return ticked
    for line in open(path, encoding='utf-8'):
        if line.startswith(('- [x]', '- [X]')) and '`' in line and '→ ' in line:
            rid = line.split('`')[1]
            ticked[rid] = line.split('→ ', 1)[1].split(' -->')[0].strip()
    return ticked


def main():
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'evals')
    errors, seen_inputs, counts, out = [], set(), Counter(), []
    for cat, text, items, alt in ROWS:
        counts[cat] += 1
        rid = f'{cat}-{counts[cat]:03d}'
        if text.lower() in seen_inputs:
            errors.append(f'{rid}: duplicate input {text!r}')
        seen_inputs.add(text.lower())
        for t in items + [x for alt_parse in (alt or []) for x in alt_parse]:
            name, q, unit = t[:3]
            for o in t[3:]:
                if isinstance(o, dict) and set(o) - {'sugar'} or isinstance(o, dict) and o.get('sugar') not in SUGAR:
                    errors.append(f'{rid}: bad modifier {o!r}')
            if unit is not None and unit not in UNITS:
                errors.append(f'{rid}: unit {unit!r} not allowed')
            if q is not None and q <= 0:
                errors.append(f'{rid}: quantity must be positive')
            if name != name.lower().strip():
                errors.append(f'{rid}: name {name!r} must be lowercase')
        row = {'id': rid, 'category': cat, 'input': text, 'expect': [item(t) for t in items]}
        if alt:
            row['alt'] = [[item(t) for t in alt_parse] for alt_parse in alt]
        out.append(row)
    if errors:
        sys.exit('\n'.join(errors))
    unknown = DEV_FORCED - {r['id'] for r in out}
    if unknown:
        sys.exit(f'DEV_FORCED names unknown rows: {sorted(unknown)}')
    dev = dev_ids(out)
    for row in out:
        row['dev'] = row['id'] in dev
        row['fresh'] = row['category'] == 'fresh'

    with open(os.path.join(root, 'golden.jsonl'), 'w') as f:
        for row in out:
            f.write(json.dumps(row, ensure_ascii=False) + '\n')

    review = os.path.join(root, 'golden-review.md')
    merge = '--merge-review' in sys.argv
    ticked = previous_ticks(review) if merge else {}
    carried = 0

    lines = ['# Golden set — review sheet', '',
             f'{len(out)} rows. Generated from `tools/golden_source.py` — **edit there, not here.**',
             'Rules: `evals/CONVENTIONS.md`. `?` = deliberately not scored. Portions marked',
             '`(assumed)` or `(vague)` are ones the user did not state — the app confirms those.', '',
             'Tick a row once you agree with it. Note anything wrong next to it and I will fix the source.', '']
    for cat in counts:
        lines += [f'## {cat} ({counts[cat]})', '']
        for row in (r for r in out if r['category'] == cat):
            # Carry a tick over only if the expectation is unchanged AND every portion is stated —
            # anything now marked assumed/vague is new information the reviewer hasn't seen.
            keep = (ticked.get(row['id']) == fmt(row['expect'], plain=True)
                    and all(i['basis'] == 'stated' for i in row['expect']))
            carried += keep
            box = '[x]' if keep else '[ ]'
            lines.append(f"- {box} `{row['id']}` **{row['input']}** → {fmt(row['expect'])}")
            for alt_parse in row.get('alt', []):
                lines.append(f"      also accepted → {fmt(alt_parse)}")
        lines.append('')
    text = '\n'.join(lines)

    # The review sheet is where a human ticks and comments. Never clobber an edited one unless
    # asked to merge. (Regenerating once destroyed a full review; it was only recoverable from
    # the editor's local history.)
    if not merge and os.path.exists(review) and open(review, encoding='utf-8').read() != text:
        review = os.path.join(root, 'golden-review.new.md')
        print('golden-review.md has edits - left untouched; fresh sheet at golden-review.new.md')
    with open(review, 'w', encoding='utf-8') as f:
        f.write(text)
    print(f'{len(out)} rows ({len(dev)} dev / {len(out) - len(dev)} holdout) -> evals/golden.jsonl, {os.path.relpath(review, root)}')
    print('  ' + ', '.join(f'{c} {n}' for c, n in counts.items()))
    if merge:
        print(f'  carried {carried} ticks over from the previous review')

    fresh_rows = [r for r in out if r['fresh']]
    if fresh_rows:
        flines = ['# Fresh test set — review sheet', '',
                  f'{len(fresh_rows)} new rows, written before any variant ran on them. Out-of-sample:',
                  'rules are never tuned on these. Same rules as `evals/CONVENTIONS.md`.', '',
                  'Tick a row if the expected answer is right; note anything wrong next to it.', '']
        flines += [f"- [ ] `{r['id']}` **{r['input']}** → {fmt(r['expect'])}" for r in fresh_rows]
        ftext = '\n'.join(flines) + '\n'
        fpath = os.path.join(root, 'fresh-review.md')
        if os.path.exists(fpath) and open(fpath, encoding='utf-8').read() != ftext:
            fpath = os.path.join(root, 'fresh-review.new.md')
            print('fresh-review.md has edits - left untouched; fresh sheet at fresh-review.new.md')
        with open(fpath, 'w', encoding='utf-8') as f:
            f.write(ftext)
        print(f'  {len(fresh_rows)} fresh rows -> {os.path.relpath(fpath, root)}')


if __name__ == '__main__':
    main()
