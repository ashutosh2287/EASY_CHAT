import json
paths = json.load(open('docs/brand/paths_final.json'))
mark_path = paths[0] + ' ' + paths[1]
header = '<?xml version="1.0" encoding="utf-8"?>\n'
vopen = '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp"\n    android:height="108dp"\n    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
vclose = '</vector>\n'
pe = '    <path android:name="splash_logo"\n        android:pathData="%s"\n        android:fillColor="@color/splash_mark"\n        android:fillType="evenOdd"/>\n' % mark_path
open('app/src/main/res/drawable/splash_logo.xml', 'w').write(header + vopen + pe + vclose)
print('wrote splash_logo.xml')
