// Jede Karte: [id, Jahr, Titel, Beschreibung in eigenen Worten, Auflösung/Hintergrund]
// Das Jahr ist das, in dem das Meme bekannt wurde – nicht unbedingt das der Vorlage.
// Beschreibungen dürfen das Jahr nicht verraten.
const KARTEN = [
['trapattoni',1998,'„Ich habe fertig“','Ein italienischer Trainer verliert bei der Pressekonferenz die Geduld mit seinen Spielern und der deutschen Grammatik.','Giovanni Trapattoni wütete am 10. März als Trainer des FC Bayern.'],
['crazyfrog',2005,'Der nervige Klingelton-Frosch','Ein computeranimiertes Wesen macht Motorengeräusche und läuft in jeder Werbepause.','Das Geräusch hatte ein Schwede schon 1997 aufgenommen. „Axel F“ wurde der Sommerhit.'],
['chocolate',2007,'Sehr tiefe Stimme, sehr langes Lied','Ein junger Mann singt mit erstaunlichem Bass am Keyboard und dreht sich zum Atmen vom Mikro weg.','Tay Zonday sang „Chocolate Rain“. Es geht darin um Rassismus.'],
['trololo',2010,'Der fröhliche Sänger ohne Text','Ein sowjetischer Bariton im braunen Anzug singt nur Silben und strahlt dabei.','Eduard Chil hatte den Auftritt Jahrzehnte vorher aufgenommen. Jetzt wurde er als „Mr. Trololo“ berühmt.'],
['sweetbrown',2012,'Dafür hat niemand Zeit','Eine Frau erzählt dem Lokalfernsehen, wie sie vor einem Brand floh. Ihr Schlusssatz wird zum Dauerbrenner.','Kimberly „Sweet Brown“ Wilkins sprach im April mit dem Sender KFOR in Oklahoma City.'],
['daniel',2016,'Lob für weiße Schuhe','Ein Schüler filmt seinen Kumpel jeden Tag und kommentiert begeistert dessen Turnschuhe.','„Damn Daniel“ brachte Daniel Lara einen lebenslangen Vorrat an Vans ein.'],
['layla',2022,'Der verbotene Ballermann-Hit','Ein Partyschlager löst eine Sexismus-Debatte aus. Manche Volksfeste streichen ihn, alle anderen singen lauter.','DJ Robin & Schürze standen damit wochenlang auf Platz 1.'],
['smiley',1982,'Der Text-Smiley','Ein Informatiker schlägt vor, Witze im Uni-Forum mit Doppelpunkt, Strich und Klammer zu markieren.','Scott Fahlman schrieb den Vorschlag am 19. September an der Carnegie Mellon University.'],
['godwin',1990,'Godwins Gesetz','Je länger eine Online-Diskussion dauert, desto sicherer kommt irgendwann ein Nazi-Vergleich.','Mike Godwin formulierte die Regel für Diskussionen im Usenet.'],
['bielefeld',1994,'Bielefeld gibt es nicht','Kennst du jemanden, der aus Bielefeld kommt? Warst du schon mal da? Na also.','Der Student Achim Held stellte die Satire am 16. Mai ins Usenet.'],
['baby',1996,'Das tanzende 3D-Baby','Ein gerendertes Baby in Windel tanzt Cha-Cha-Cha und wandert per E-Mail um die Welt.','Später tanzte es sogar in der Serie „Ally McBeal“.'],
['base',2001,'Schlecht übersetztes Videospiel','„All your base“: Ein verunglückter englischer Satz aus einem alten Weltraumspiel wird in Hunderte Fotos montiert.','Das Spiel „Zero Wing“ war da schon rund zehn Jahre alt.'],
['badger',2003,'Dachse, Pilz, Schlange','Zeichentrick-Dachse machen in Endlosschleife Gymnastik, dazwischen ein Pilz. Und eine Schlange.','Die Flash-Animation stammt vom Briten Jonti Picking.'],
['numa',2004,'Der Mann am Schreibtisch singt mit','Mit Headset vor der Webcam, Arme in der Luft: Jemand feiert einen moldauischen Pophit völlig ab.','Gary Brolsma stellte sein Video zu „Dragostea Din Tei“ im Dezember online.'],
['chuck',2005,'Chuck-Norris-Witze','Er kann bis unendlich zählen. Zweimal. Absurde „Fakten“ über einen Actionstar.','Die Witze begannen mit einem anderen Schauspieler: Vin Diesel.'],
['zoo',2005,'Das allererste YouTube-Video','19 Sekunden Elefanten, davor ein junger Mann, der ihre langen Rüssel lobt.','Mitgründer Jawed Karim lud „Me at the zoo“ am 23. April hoch.'],
['leeroy',2005,'Leeroy stürmt los','Die Gruppe plant minutenlang den Kampf. Ein Spieler brüllt seinen Namen, rennt hinein, alle sterben.','Das Video aus „World of Warcraft“ war gestellt.'],
['bruno',2006,'Problembär Bruno','Ein Braunbär wandert durch Bayern, der Ministerpräsident unterscheidet Normalbär, Schadbär und Problembär.','Edmund Stoibers Bärenrede wurde ein Klassiker. Bruno steht heute im Museum in München.'],
['evolution',2006,'Tanzgeschichte in sechs Minuten','Ein Mann tanzt sich allein auf der Bühne von Elvis bis Hip-Hop durch die Jahrzehnte.','Judson Laipplys „Evolution of Dance“ war lange das meistgesehene YouTube-Video.'],
['rickroll',2007,'Rickrolling','Du klickst auf einen vielversprechenden Link und landest bei einem 80er-Hit.','Das Lied ist von 1987, der Streich startete auf 4chan.'],
['prairie',2007,'Der dramatische Blick','Ein kleines Nagetier dreht sich ruckartig um. Dazu donnert Musik.','Oft „Dramatic Chipmunk“ genannt, ist aber ein Präriehund aus einer japanischen TV-Show.'],
['lolcat',2007,'Katzen mit falscher Grammatik','Katzenfotos mit weißer Blockschrift: Das Tier bittet in kaputtem Englisch um einen Cheeseburger.','Die Seite „I Can Has Cheezburger?“ startete im Januar.'],
['charlie',2007,'Charlie beißt','Zwei kleine Brüder im Sessel. Der große steckt dem Baby den Finger in den Mund. Fehler.','2021 wurde das Video als NFT für rund 760.000 Dollar versteigert.'],
['troll',2008,'Das Trollface','Eine hingekritzelte Fratze mit viel zu breitem Grinsen steht für alle, die andere im Netz ärgern.','Gezeichnet hat sie der Student Carlos Ramirez in Paint.'],
['keycat',2009,'Die Katze am Keyboard','Eine Katze im blauen Shirt spielt jeden aus dem Bild, dem gerade etwas missglückt ist.','Gefilmt wurde Kater „Fatso“ schon in den 80ern.'],
['kanye',2009,'„Ich lass dich gleich ausreden“','Ein Rapper nimmt einer jungen Sängerin bei der Preisverleihung das Mikrofon weg.','Kanye West unterbrach Taylor Swift bei den MTV Video Music Awards.'],
['paul',2010,'Krake Paul','Ein Oktopus in Oberhausen tippt Fußballspiele, indem er Muscheln aus Kästen holt. Er liegt immer richtig.','Paul sagte bei der WM in Südafrika alle acht Spiele korrekt voraus.'],
['vuvuzela',2010,'Tröööööt','Eine Plastiktröte klingt im Fernsehen wie ein Hornissenschwarm. YouTube baut sogar einen Tröten-Knopf ein.','Die Vuvuzela wurde bei der Fußball-WM in Südafrika berühmt.'],
['rainbow',2010,'Doppelter Regenbogen','Ein Mann filmt den Himmel über Yosemite und weint vor Glück. Was bedeutet das?','Paul Vasquez’ Video war erst Monate später ein Hit.'],
['keanu',2010,'Trauriger Star auf der Bank','Ein Hollywoodstar sitzt allein auf einer Parkbank und isst ein Sandwich. Das Netz leidet mit.','„Sad Keanu“ brachte Fans dazu, einen „Cheer up Keanu“-Tag auszurufen.'],
['nyan',2011,'Pixelkatze mit Regenbogen','Halb Katze, halb Gebäck, fliegt sie durchs All und zieht einen Regenbogen hinter sich her.','Nyan Cat stammt von Chris Torres, das Video erschien im April.'],
['planking',2011,'Planking','Steif wie ein Brett auf dem Bauch liegen, an möglichst unpassenden Orten. Foto machen, fertig.','Der Trend lief schon früher unter „Lying Down Game“, wurde aber jetzt weltweit bekannt.'],
['friday',2011,'Endlich Wochenende, das Lied','Eine 13-Jährige besingt einen Wochentag. Millionen nennen es das schlechteste Lied der Welt und hören es weiter.','Rebecca Black hat „Friday“ später selbst neu aufgenommen.'],
['gangnam',2012,'Der unsichtbare Pferderitt','Ein Südkoreaner mit Sonnenbrille reitet tanzend ohne Pferd durch einen Nobelbezirk.','„Gangnam Style“ erreichte als erstes YouTube-Video eine Milliarde Aufrufe.'],
['grumpycat',2012,'Die schlecht gelaunteste Katze','Mundwinkel ganz unten: Diese Katze hatte einmal Spaß. Es war furchtbar.','Tardar Sauce schaute wegen einer Fehlstellung im Kiefer so. Sie starb 2019.'],
['ecce',2012,'Die missglückte Jesus-Restaurierung','Eine Rentnerin bessert in einer spanischen Kirche ein Fresko aus. Danach pilgern Touristen dorthin.','Cecilia Giménez’ Werk in Borja brachte dem Ort viel Eintrittsgeld.'],
['baumgartner',2012,'Sprung aus der Stratosphäre','Ein Mann im Raumanzug tritt aus einer Kapsel. Kurz darauf springt er in Montagen überall herunter.','Felix Baumgartner sprang am 14. Oktober aus rund 39 Kilometern Höhe.'],
['harlem',2013,'Erst tanzt einer, dann alle','Eine Person mit Helm zuckt allein, dann kommt der Bass und der ganze Raum dreht durch.','Der „Harlem Shake“ überrollte im Februar Büros, Unis und Kasernen.'],
['doge',2013,'So Hund. Viel wow.','Ein Shiba Inu schaut skeptisch zur Seite, um ihn herum bunte Wortfetzen.','Hündin Kabosu wurde 2010 fotografiert. Im Dezember kam der Dogecoin.'],
['neuland',2013,'Das Internet ist Neuland','Die Bundeskanzlerin nennt das Netz neben dem US-Präsidenten „für uns alle Neuland“. Das Netz lacht.','Angela Merkel sagte das am 19. Juni beim Besuch von Barack Obama.'],
['raute',2013,'Die Raute am Bahnhof','Ein riesiges Wahlplakat in Berlin zeigt nur zwei Hände. Jeder weiß, wem sie gehören.','Das CDU-Plakat bestand aus über 2000 Fotos von Händen.'],
['fuchs',2013,'Was sagt der Fuchs?','Zwei norwegische Brüder fragen in Tierkostümen, welches Geräusch ein bestimmtes Tier macht.','Ylvis wollten damit eigentlich nur ihre Fernsehshow bewerben.'],
['icebucket',2014,'Eiswürfel über den Kopf','Eimer hoch, kreischen, drei Freunde nominieren. Selbst Bill Gates macht mit.','Die Ice Bucket Challenge sammelte über 100 Millionen Dollar für die ALS-Forschung.'],
['selfie',2014,'Das Oscar-Selfie','Eine Moderatorin holt mitten in der Gala das Handy raus und quetscht ein Dutzend Stars aufs Bild.','Ellen DeGeneres’ Tweet brach den Retweet-Rekord.'],
['monkey',2014,'Wem gehört das Affen-Selfie?','Ein Makake drückt selbst auf den Auslöser und grinst. Anwälte streiten über das Urheberrecht.','Das Foto entstand 2011, der große Streit zwischen Fotograf und Wikimedia begann jetzt.'],
['dress',2015,'Das Kleid','Blau-schwarz oder weiß-gold? Ein Foto spaltet Familien.','In echt ist es blau-schwarz.'],
['varoufake',2015,'Echter oder falscher Mittelfinger?','Ein Satiriker behauptet, er habe die Geste eines griechischen Ministers gefälscht. Oder auch nicht.','Jan Böhmermanns „Varoufake“ ließ halb Deutschland rätseln.'],
['shark',2015,'Der linke Hai','In der Halbzeitshow tanzt ein Hai neben dem Popstar. Er kennt die Schritte offenbar nicht.','„Left Shark“ stahl Katy Perry beim Super Bowl die Schau.'],
['rat',2015,'Die Pizza-Ratte','Eine Ratte schleppt ein ganzes Stück Pizza die U-Bahn-Treppe hinunter.','Gefilmt im September in einer Station in New York.'],
['harambe',2016,'Harambe','Ein Gorilla wird im Zoo erschossen, nachdem ein Kind ins Gehege fiel. Das Netz trauert, erst ernst, dann absurd.','Der Vorfall geschah am 28. Mai im Zoo von Cincinnati.'],
['bottleflip',2016,'Flasche werfen, Flasche steht','Halb volle Plastikflasche, ein Schwung, Ruhe vor der Landung. Lehrer verzweifeln.','Auslöser war der Auftritt eines Schülers bei einer Talentshow in North Carolina.'],
['pokemongo',2016,'Monsterjagd im Stadtpark','Hunderte rennen nachts mit dem Handy durch den Park, weil dort etwas Seltenes sitzt.','Pokémon Go erschien im Juli.'],
['mannequin',2016,'Alle stehen still','Die Kamera fährt durch einen Raum voller eingefrorener Menschen. Niemand blinzelt.','Die Mannequin Challenge begann an einer Schule in Florida.'],
['ppap',2016,'Stift, Ananas, Apfel','Ein Mann im Leopardenmuster steckt gedanklich Obst auf Kugelschreiber und tanzt dazu.','Pikotaro ist eine Kunstfigur des japanischen Komikers Daimaou Kosaka.'],
['boaty',2016,'Boaty McBoatface','Großbritannien lässt das Netz über den Namen eines Forschungsschiffs abstimmen. Fehler.','Das Schiff heißt nun „Sir David Attenborough“. Ein kleines U-Boot bekam den Siegernamen.'],
['fidget',2017,'Der Kreisel für nervöse Finger','Drei Arme, ein Kugellager: Plötzlich dreht sich auf jedem Schulhof etwas.','Nach wenigen Monaten lagen die Fidget Spinner im Ramsch.'],
['boyfriend',2017,'Der abgelenkte Freund','Ein Mann dreht sich nach einer Frau um, seine Freundin ist entsetzt. Alle drei bekommen Beschriftungen.','Das Stockfoto machte Antonio Guillem in Girona.'],
['saltbae',2017,'Salz über den Unterarm','Ein Metzger mit Sonnenbrille lässt Salz elegant am Ellbogen herabrieseln.','Nusret Gökçes Video erschien im Januar.'],
['covfefe',2017,'Covfefe','Ein US-Präsident twittert nachts ein Wort, das es nicht gibt. Der Satz endet einfach.','Donald Trumps Tweet erschien am 31. Mai.'],
['yanny',2018,'Yanny oder Laurel?','Eine Tonaufnahme, ein Wort und zwei Lager, die sich gegenseitig für taub halten.','Ursprung war die Aussprachehilfe eines Online-Wörterbuchs.'],
['moth',2018,'Motte liebt Lampe','Ein Nachtfalter mit einem einzigen Wunsch: LAMPE.','Los ging es im Sommer mit einem Mottenfoto auf Reddit.'],
['ehrenmann',2018,'Ehrenmann, Ehrenfrau','Jemand bringt dir einen Döner mit? Dafür gibt es jetzt ein offizielles Jugendwort.','Die Langenscheidt-Jury kürte „Ehrenmann/Ehrenfrau“.'],
['egg',2019,'Das Ei','Ein schlichtes braunes Ei will das beliebteste Foto auf Instagram werden. Und schafft es.','Es überholte im Januar Kylie Jenner.'],
['area51',2019,'Sturm auf Area 51','Über zwei Millionen Menschen sagen online zu, eine geheime Militärbasis zu überrennen.','Am 20. September kamen dann nur ein paar Tausend in die Wüste von Nevada.'],
['yellcat',2019,'Frau schreit Katze an','Links eine aufgelöste Frau, rechts eine weiße Katze, die vor ihrem Salat nichts versteht.','Zwei Bilder ohne jeden Zusammenhang. Kater Smudge lebte in Kanada.'],
['rezo',2019,'Blaue Haare gegen die CDU','Ein YouTuber rechnet 55 Minuten lang mit einer Partei ab, kurz vor der Europawahl.','Rezos Video „Die Zerstörung der CDU“ erschien im Mai.'],
['coffin',2020,'Die tanzenden Sargträger','Etwas geht schief, Schnitt: Sechs Männer in Anzügen tanzen mit einem Sarg zu Techno.','Die Gruppe um Benjamin Aidoo kommt aus Ghana.'],
['klopapier',2020,'Klopapier-Hamster','Leere Regale, volle Einkaufswagen, Tortenbäcker formen Rollen aus Fondant.','Im März 2020 rettete die Klopapiertorte manchem Bäcker das Geschäft.'],
['fly',2020,'Die Fliege in der TV-Debatte','Zwei Kandidaten streiten ernst. Eine Fliege sitzt rund zwei Minuten auf dem Kopf des einen.','Mike Pence bemerkte sie im Oktober offenbar nicht.'],
['bernie',2021,'Senator mit Strickfäustlingen','Beine überschlagen, dicke Handschuhe, Maske: Ein Politiker friert sich in jedes Bild der Kunstgeschichte.','Bernie Sanders saß so bei Joe Bidens Amtseinführung am 20. Januar.'],
['evergiven',2021,'Schiff steckt fest','Ein Containerriese liegt quer im Kanal. Daneben ein winziger Bagger, mit dem sich alle identifizieren.','Die „Ever Given“ blockierte den Suezkanal sechs Tage lang.'],
['zoomcat',2021,'„Ich bin keine Katze“','Ein Anwalt erscheint zur Online-Verhandlung als Kätzchen und bekommt den Filter nicht weg.','Rod Ponton war trotzdem bereit, weiterzumachen.'],
['wellerman',2021,'Seemannslieder auf TikTok','Ein schottischer Postbote singt ein altes Walfängerlied. Tausende singen mehrstimmig dazu.','Nathan Evans kündigte seinen Job und landete auf Platz 1.'],
['gamestop',2021,'Kleinanleger gegen Hedgefonds','Ein Internetforum kauft Aktien einer kriselnden Spielekette. Bis zum Mond!','Die GameStop-Aktie stieg im Januar zeitweise auf über 400 Dollar.'],
['wordle',2022,'Grüne und gelbe Kästchen','Plötzlich postet jeder kleine bunte Quadrate. Fünf Buchstaben, sechs Versuche, ein Rätsel am Tag.','Josh Wardle hatte Wordle für seine Partnerin gebaut.'],
['slap',2022,'Ohrfeige auf der Bühne','Ein Schauspieler steigt auf die Bühne und ohrfeigt den Moderator. Danach gewinnt er den Hauptpreis.','Will Smith schlug Chris Rock bei der Oscar-Gala im März.'],
['corn',2022,'Der Junge, der Mais liebt','Ein Kind erklärt im Interview, warum es kaum etwas Schöneres gibt als dieses Gemüse. Es hat ja Saft.','Aus dem Interview wurde ein Lied, aus dem Jungen der „Corn Kid“.'],
['lettuce',2022,'Salat gegen Premierministerin','Eine Zeitung streamt einen Salatkopf mit Perücke. Hält er länger durch als die Regierungschefin?','Er gewann. Liz Truss kündigte nach 45 Tagen im Amt ihren Rücktritt an.'],
['barbenheimer',2023,'Rosa Puppe trifft Atombombe','Zwei grundverschiedene Filme starten am selben Tag. Das Netz macht ein Doppelprogramm daraus.','Der Kinostart war in Deutschland am 20. Juli.'],
['wildschwein',2023,'Die Löwin von Kleinmachnow','Polizei und Jäger suchen südlich von Berlin eine Raubkatze. Es war dann wohl etwas anderes.','Fachleute hielten das gefilmte Tier am Ende für ein Wildschwein.'],
['rome',2023,'Wie oft denkst du ans Römische Reich?','Frauen fragen ihre Partner und sind über die Antwort entsetzt: täglich.','Der TikTok-Trend lief im September.'],
['moodeng',2024,'Das wütende Mini-Nilpferd','Rund, glänzend, beißt alles: Ein Zwergflusspferd in Thailand wird zum Weltstar.','Moo Deng heißt übersetzt etwa „hüpfendes Schwein“.'],
['dikec',2024,'Silber mit Hand in der Tasche','Ein Sportschütze tritt ohne Spezialausrüstung an, mit normaler Brille und ganz entspannt.','Yusuf Dikeç gewann in Paris Silber im Mixed.'],
['raygun',2024,'Die Känguru-Breakerin','Eine Dozentin aus Australien tanzt bei Olympia wie ein Beuteltier. Null Punkte, weltberühmt.','Rachael „Raygun“ Gunn trat in Paris an, wo Breaking olympisch war.'],
['demure',2024,'Sehr zurückhaltend, sehr achtsam','Eine Creatorin erklärt, wie man dezent zur Arbeit geht. Danach ist alles „demure“.','Jools Lebrons Video ging im August viral.'],
['dubai',2024,'Die Schokolade mit Pistazie','Knack, grüne Füllung, Fadenteig: Leute stehen stundenlang für eine einzige Tafel an.','Die Dubai-Schokolade löste in Deutschland Schlangen vor Läden aus.'],
['aura',2024,'Plus tausend Aura','Cool gestolpert? Pluspunkte. Winkend den Bus verpasst? Minus.','„Aura“ wurde in Deutschland Jugendwort des Jahres.'],
['brainrot',2025,'Italienische KI-Tiere','Hai mit Turnschuhen, Krokodil als Bomber: KI-Wesen mit pseudo-italienischen Namen.','„Italian Brainrot“ breitete sich ab Januar auf TikTok aus.'],
['gorilla',2025,'100 Männer gegen einen Gorilla','Wer gewinnt? Das Netz diskutiert Taktiken, Zoologen müssen Interviews geben.','Die alte Streitfrage ging im April nach einem Tweet viral.'],
['louvre',2025,'Der deutsche Möbellift','Einbrecher nutzen in Paris einen Schrägaufzug. Der Hersteller aus dem Sauerland macht Werbung daraus.','Nach dem Louvre-Raub im Oktober warb Böcker mit „Wenn’s mal wieder schnell gehen muss“.'],
['sixseven',2025,'Sechs, sieben','Zwei Zahlen, zwei wippende Hände. Was es bedeutet, weiß niemand. Lehrer hören es täglich.','Dictionary.com machte „67“ zum Wort des Jahres.']
].map(([id,jahr,titel,text,info])=>({id,jahr:+jahr,titel,text,info}));

// Emoji-Rätselbild und Suchbegriff für „Original ansehen“
const EXTRA = {
smiley:['💻🙂','Scott Fahlman first smiley 1982'],godwin:['💬📈','Godwin\'s law'],bielefeld:['🏙️❓','Bielefeld-Verschwörung'],baby:['👶🕺','Dancing Baby 1996'],
base:['🚀💬','All your base are belong to us'],badger:['🦡🍄🐍','Badger Badger Badger'],numa:['🎧🙌','Numa Numa Gary Brolsma'],chuck:['🤠🥋','Chuck Norris Facts'],
zoo:['🐘📹','Me at the zoo'],leeroy:['⚔️🏃','Leeroy Jenkins'],bruno:['🐻🌲','Problembär Bruno Stoiber'],evolution:['🕺⏳','Evolution of Dance'],
rickroll:['🔗🎤','Rickroll'],prairie:['🐿️⚡','Dramatic Chipmunk'],lolcat:['🐱🍔','I can has cheezburger lolcat'],charlie:['👶☝️','Charlie bit my finger'],
troll:['✏️😁','Trollface'],keycat:['🐈🎹','Keyboard Cat'],kanye:['🎤✋','Kanye West Taylor Swift VMA 2009'],paul:['🐙⚽','Krake Paul WM 2010'],
vuvuzela:['📯🐝','Vuvuzela WM 2010'],rainbow:['🌈😭','Double Rainbow'],keanu:['🥪😔','Sad Keanu'],nyan:['🐱🌈','Nyan Cat'],planking:['🧍↪️','Planking'],
friday:['📅🎶','Rebecca Black Friday'],gangnam:['🕶️🐎','Gangnam Style'],grumpycat:['😾👎','Grumpy Cat'],ecce:['🖌️⛪','Ecce Homo Borja Restaurierung'],
baumgartner:['🧑‍🚀🪂','Felix Baumgartner Stratos'],harlem:['🪖🕺','Harlem Shake Meme'],doge:['🐕✨','Doge Meme'],neuland:['🌐🏝️','Merkel Neuland'],
raute:['👐♦️','Merkel-Raute Plakat Berlin'],fuchs:['🦊🔊','Ylvis The Fox'],icebucket:['🪣🧊','Ice Bucket Challenge'],selfie:['🤳🏆','Oscar Selfie Ellen'],
monkey:['🐒📸','Monkey selfie copyright'],dress:['👗❓','The dress blue black white gold'],varoufake:['🖕🤥','Böhmermann Varoufake'],shark:['🦈💃','Left Shark'],
rat:['🐀🍕','Pizza Rat'],harambe:['🦍🕯️','Harambe Meme'],bottleflip:['🍾🔄','Water Bottle Flip'],pokemongo:['📱🌳','Pokémon Go 2016'],mannequin:['🧍🎥','Mannequin Challenge'],
ppap:['🖊️🍍🍎','PPAP Pikotaro'],boaty:['🚢🗳️','Boaty McBoatface'],fidget:['🌀👆','Fidget Spinner'],boyfriend:['👫👀','Distracted Boyfriend'],saltbae:['🧂🥩','Salt Bae'],
covfefe:['🌙🐦','Covfefe'],yanny:['👂⚔️','Yanny Laurel'],moth:['🦋💡','Moth Lamp Meme'],ehrenmann:['🤝👑','Ehrenmann Jugendwort 2018'],egg:['🥚❤️','Instagram World Record Egg'],
area51:['👽🏃','Storm Area 51'],yellcat:['😱🥗🐈','Woman yelling at cat'],rezo:['💙🗳️','Rezo Zerstörung der CDU'],coffin:['⚰️🕺','Coffin Dance'],klopapier:['🧻🛒','Klopapier hamstern Torte'],
fly:['🪰🎙️','Mike Pence Fliege'],bernie:['🧤🪑','Bernie Sanders mittens meme'],evergiven:['🚢🚜','Ever Given Bagger Meme'],zoomcat:['⚖️🐱','I\'m not a cat lawyer Zoom'],
wellerman:['🐋🎶','Nathan Evans Wellerman'],gamestop:['📈🚀','GameStop Reddit Aktie'],wordle:['🟩🟨','Wordle'],slap:['🖐️🏆','Will Smith Chris Rock'],corn:['🌽🥰','Corn Kid'],
lettuce:['🥬👱‍♀️','Liz Truss lettuce'],barbenheimer:['🎀💥','Barbenheimer'],wildschwein:['🦁🐗','Löwin Kleinmachnow'],rome:['🏛️💭','Roman Empire TikTok trend'],
moodeng:['🦛😡','Moo Deng'],dikec:['🔫🥈','Yusuf Dikec Olympia Meme'],raygun:['🦘🤸','Raygun Breaking Olympia'],demure:['💅🤫','very demure very mindful'],
dubai:['🍫💚','Dubai-Schokolade Hype'],aura:['😎➕','Aura Jugendwort 2024'],brainrot:['🦈👟','Italian Brainrot'],gorilla:['🦍💪','100 men vs 1 gorilla'],
louvre:['🪜💎','Böcker Möbellift Louvre Werbung'],sixseven:['6️⃣7️⃣','67 meme'],trapattoni:['⚽🍾','Trapattoni Wutrede'],crazyfrog:['🐸🏍️','Crazy Frog'],chocolate:['🍫🌧️','Chocolate Rain'],trololo:['🎤😀','Trololo'],sweetbrown:['🔥⏰','Sweet Brown'],daniel:['👟😍','Damn Daniel'],layla:['🍻🎶','Layla DJ Robin Schürze']
};
KARTEN.forEach(k => [k.bild, k.suche] = EXTRA[k.id]);

// O-Töne: [YouTube-Video, Startsekunde, optional Endsekunde]. Das Spiel streamt sie, es liegt keine Tondatei im Repo.
// Klemmt einer (gelöscht, Einbetten gesperrt), hier einfach die Video-Kennung austauschen.
const TON = {
trapattoni:['ub1zsUD7UNQ',0],base:['8fvTxv46ano',0],badger:['EIyixC9NsLI',0],numa:['Cqd1Gvq-RBY',0],zoo:['jNQXAC9IVRw',0],leeroy:['hooKVstzbz0',75],
crazyfrog:['k85mRPqvMbE',0],bruno:['l0CW9Bi3LsI',0],evolution:['dMH0bHeiRNg',0],rickroll:['dQw4w9WgXcQ',42],prairie:['mfhBM_Yay6w',0],charlie:['6f9m4GIX-D8',0],
chocolate:['EwTZ2xpQwpA',0],keycat:['J---aiyznGQ',0],kanye:['RvaakT52RjQ',0],vuvuzela:['bKCIFXqhLzo',0],rainbow:['OQSNhk5ICTI',0],trololo:['oavMtUWDBTM',0],
nyan:['2yJgwwDcgV8',0],friday:['kfVsfOSbJY0',0],gangnam:['9bZkp7q19f0',60],sweetbrown:['ydmPh4MXT3g',0],harlem:['8vJiSSAMNWw',0],neuland:['513V2htGJDo',0],
fuchs:['jofNR_WkoCE',40],varoufake:['Vx-1LQu6mAE',0],ppap:['Ct6BUPvE2sM',0],daniel:['kfFcyTuopbI',0],yanny:['_JU32woeNho',0],rezo:['4Y1lZQsyuSQ',0],
coffin:['mTukpHrsqYA',0],zoomcat:['lGOofzZOyl8',0],wellerman:['qP-7GNoDJ5c',0],corn:['ZFLvwhiSnKk',0],slap:['Z8LtP1GsoeA',0],layla:['vQIIpesCiew',0],
brainrot:['n3AWqcHGjwE',0],sixseven:['07xpV4ix2K8',0]
};
KARTEN.forEach(k => { k.ton = TON[k.id] || null; });

// Eigene Clips vom Schnittplatz (schnitt.html) als Karten dazunehmen
if (typeof localStorage !== 'undefined') try {
  const sauber = (t) => String(t).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
  for (const c of JSON.parse(localStorage.getItem('memozaen-clips')) || []) {
    if (!/^[\w-]{11}$/.test(c.v) || !c.titel.trim() || !/^(19|20)\d\d$/.test(c.jahr) || !(c.e > c.a)) continue;
    KARTEN.push({ id: `clip-${c.v}-${c.a}`, jahr: +c.jahr, titel: sauber(c.titel), text: 'Ein Clip von eurem Schnittplatz.', info: '', bild: '✂️', suche: c.titel, ton: [c.v, +c.a, +c.e] });
  }
} catch { /* ohne eigene Clips weiter */ }
