import re, sys
T = {
 'values': {
  'onboarding_welcome_title': 'Every exercise has a level',
  'onboarding_welcome_body': 'Your level sets the weight and reps.',
  'onboarding_tiers_body': 'The colour shows how strong a level is.',
  'onboarding_steps_title': 'Each step adds a rep',
  'onboarding_steps_body': 'Finish all your sets to reach the next step.',
  'onboarding_progression_title': 'Then the weight goes up',
  'onboarding_progression_body': 'After the last step you move up a level.',
  'onboarding_lock_title': 'Lock a level in place',
  'onboarding_lock_body': 'A locked exercise keeps its level.',
  'onboarding_custom_title': 'Or set it yourself',
  'onboarding_custom_body': 'Turn the level system off to type your own.',
 },
 'values-de': {
  'onboarding_welcome_title': 'Jede Übung hat ein Level',
  'onboarding_welcome_body': 'Dein Level bestimmt Gewicht und Wiederholungen.',
  'onboarding_tiers_body': 'Die Farbe zeigt, wie stark ein Level ist.',
  'onboarding_steps_title': 'Jede Stufe: eine Wdh. mehr',
  'onboarding_steps_body': 'Schaffe alle Sätze für die nächste Stufe.',
  'onboarding_progression_title': 'Dann steigt das Gewicht',
  'onboarding_progression_body': 'Nach der letzten Stufe steigst du ein Level auf.',
  'onboarding_lock_title': 'Ein Level festhalten',
  'onboarding_lock_body': 'Eine gesperrte Übung behält ihr Level.',
  'onboarding_custom_title': 'Oder selbst eintragen',
  'onboarding_custom_body': 'Schalte das Level-System aus und tippe selbst.',
 },
 'values-it': {
  'onboarding_welcome_title': 'Ogni esercizio ha un livello',
  'onboarding_welcome_body': 'Il livello decide peso e ripetizioni.',
  'onboarding_tiers_body': 'Il colore mostra quanto è forte un livello.',
  'onboarding_steps_title': 'Ogni stadio, una ripetizione in più',
  'onboarding_steps_body': 'Completa tutte le serie per lo stadio dopo.',
  'onboarding_progression_title': 'Poi il peso aumenta',
  'onboarding_progression_body': "Dopo l\\'ultimo stadio sali di livello.",
  'onboarding_lock_title': 'Blocca un livello',
  'onboarding_lock_body': 'Un esercizio bloccato mantiene il livello.',
  'onboarding_custom_title': 'Oppure scrivilo tu',
  'onboarding_custom_body': 'Disattiva i livelli e inserisci i tuoi valori.',
 },
}
for d, kv in T.items():
    p = f'{d}/strings.xml'
    s = open(p, encoding='utf-8').read()
    for k, v in kv.items():
        pat = re.compile(r'(<string name="%s">)(.*?)(</string>)' % k)
        assert len(pat.findall(s)) == 1, (p, k)
        s = pat.sub(lambda m: m.group(1) + v + m.group(3), s)
    for k in ('onboarding_locked', 'onboarding_unlocked'):
        pat = re.compile(r'\n[ \t]*<string name="%s">.*?</string>' % k)
        assert len(pat.findall(s)) == 1, (p, k)
        s = pat.sub('', s)
    open(p, 'w', encoding='utf-8').write(s)
    print('ok', p)
