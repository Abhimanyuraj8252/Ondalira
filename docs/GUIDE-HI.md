# Ondalira का परीक्षण

यह विकास संस्करण है। Android 8 या उससे नया फ़ोन चाहिए। फोन पर महत्वपूर्ण फ़ाइलों की कॉपी रखें। Debug और आगे आने वाले stable build के package और signing key अलग हैं। एक से दूसरे में डेटा अपने आप नहीं जाएगा। अलग CI runs के debug signatures बदल सकते हैं।

1. **पहली बार** — अपने फ़ोन के लिए ARM64 या Universal debug APK चुनें। केवल ज़रूरी storage permissions दें। निजी फ़ाइलों से परीक्षण शुरू न करें।
2. **छिपी फ़ाइलें** — Library → A–Z → Filters खोलें। Audio Files, Show hidden folders and files और Show .nomedia Folders अलग विकल्प हैं। दोनों बंद होने पर सामान्य वीडियो ही दिखना चाहिए। एक फ़ाइल दोनों नियमों में आती है तो उसे देखने के लिए दोनों चालू करें।
3. **NEW** — 20 मिनट के नए वीडियो को दो सेकंड चलाकर लौटें। NEW हटना चाहिए और वीडियो पूरा देखा हुआ नहीं दिखना चाहिए। Settings में Player के अंदर Clear NEW से समय बदलें।
4. **एक साथ कई वीडियो** — Long press से चुनें, नीचे आँख के निशान वाला Watch status खोलें। Clear NEW से resume बदलना नहीं चाहिए। Undo दबाकर पुरानी स्थिति देखें। Mark watched, Mark unwatched और Restore NEW अलग विकल्प हैं।
5. **Quick Scene** — Settings → Plugins में built-in sample इंस्टॉल करें, अनुमति पढ़कर enable करें। स्थानीय वीडियो में Bookmarks → Save current scene दबाएँ। Bookmark सूची में समय देखें। Disable and revoke से अनुमति हटाएँ। इस preview में केवल तय sample समर्थित है।
6. **सेटिंग बैकअप** — Settings → Advanced → Backup & Restore → Export Settings में श्रेणी चुनें और XML सुरक्षित फ़ोल्डर में सहेजें। Import Settings से XML खोलें। दूसरे फ़ोन पर सर्वर में फिर से sign in करें। बैकअप encrypted नहीं है। इसे सार्वजनिक रूप से न भेजें। संवेदनशील जानकारी, plugins और watch history की पूरी बहाली सत्यापित नहीं है।
7. **Anime और Downloads** — पुराने player की skip और link सुविधाओं का परीक्षण अभी बाकी है। गलत episode पर auto-skip बंद रखें। Download में बाधा आने पर पहले मौजूदा job और फ़ाइल जाँचें। Automatic recovery और नया format picker अभी सत्यापित नहीं हैं।

इस सूची में अपेक्षित व्यवहार है। इसे पूर्ण device परीक्षण का प्रमाण न मानें।
