"""Generates per-book lang, item models, textures, appearance and placeholder books for guidetech."""
import json, os, colorsys
from PIL import Image
R = 'src/main/resources/assets/guidetech'
BOOKS = [  # key, ru name, en name, cover color (hex)
 ('energy','Справочник: энергия и провода','Guide: Energy & Cables',0x3A3A3A),
 ('ic2','Справочник: IndustrialCraft 2','Guide: IndustrialCraft 2',0x4F6B2F),
 ('mekanism','Справочник: Mekanism','Guide: Mekanism',0x2F5F8F),
 ('thermal','Справочник: Thermal','Guide: Thermal',0x8F2F2F),
 ('ie','Справочник: Immersive Engineering','Guide: Immersive Engineering',0x7A5A3A),
 ('ae2','Справочник: Applied Energistics 2','Guide: Applied Energistics 2',0x4A3A7A),
 ('enderio','Справочник: Ender IO','Guide: Ender IO',0x2F6F5F),
 ('draconic','Справочник: Draconic Evolution','Guide: Draconic Evolution',0x5A1F6F),
 ('buildcraft','Справочник: BuildCraft','Guide: BuildCraft',0x8F6F1F),
 ('forestry','Справочник: Forestry','Guide: Forestry',0x3F6F2F),
 ('flux','Справочник: Flux Networks','Guide: Flux Networks',0x1F3F6F),
]
def w(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, 'w', encoding='utf-8', newline='\n').write(text)
ru = ['itemGroup.guidetech=Справочники по технике']
en = ['itemGroup.guidetech=Tech Guides']
src = Image.open(R + '/textures/items/guide.png').convert('RGBA')
for key, rn, enn, col in BOOKS:
    ru.append(f'item.guidetech.guide.{key}.name={rn}')
    en.append(f'item.guidetech.guide.{key}.name={enn}')
    w(f'{R}/models/item/guide_{key}.json', json.dumps({'parent':'item/generated','textures':{'layer0':f'guidetech:items/guide_{key}'}}, indent=2))
    # recolor: keep lightness, set hue/saturation of the cover color for saturated pixels
    tr, tg, tb = [(col >> s & 255)/255 for s in (16,8,0)]
    th, tl, ts = colorsys.rgb_to_hls(tr, tg, tb)
    img = src.copy(); px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r,g,b,a = px[x,y]
            if not a: continue
            hh, ll, ss = colorsys.rgb_to_hls(r/255,g/255,b/255)
            if ss > 0.25:
                nr,ng,nb = colorsys.hls_to_rgb(th, ll, max(ss*0.9, 0.35))
                px[x,y] = (int(nr*255),int(ng*255),int(nb*255),a)
    img.save(f'{R}/textures/items/guide_{key}.png')
    b = f'{R}/books/{key}'
    if not os.path.exists(b + '/index.json'):  # placeholder until the real book is generated
        w(b+'/index.json', json.dumps([{'name':'intro','data':'sections/intro.json'}], indent=2))
        for lang in ('ru_ru','en_us'):
            w(f'{b}/{lang}/sections/intro.json', json.dumps([{'name':'welcome','type':'text','data':'intro/welcome.json'}], ensure_ascii=False, indent=2))
            w(f'{b}/{lang}/intro/welcome.json', json.dumps({'title':rn,'text':[{'text':'Книга в работе.'}]}, ensure_ascii=False, indent=2))
        w(b+'/appearance.json', json.dumps({'title':rn.split(': ',1)[1],'subtitle':'Справочник','drawSectionListText':True,'coverColor':col}, ensure_ascii=False, indent=2))
        w(b+'/ru_ru/language.lang', 'intro=Вступление\n')
        w(b+'/en_us/language.lang', 'intro=Вступление\n')
w(R+'/lang/ru_ru.lang', '\n'.join(ru)+'\n')
w(R+'/lang/en_us.lang', '\n'.join(en)+'\n')
