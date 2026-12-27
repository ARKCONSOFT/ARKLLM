"""Verify actual release DEX preserves Gson schema and JNI/manifest ABI."""
from pathlib import Path
import glob, struct, sys
prefix='Ldev/arkcon/llm/'
def cls(n): return prefix+n+';'
required={
    'Book':['prefs','chats','current'],
    'Options':['profile','rules','mail','whatsapp','notes','custom','mode','temp','k','p','context','output','backend','font','saver','auto','speed','lang','ec','offline','selected','vision','stats'],
    'ThreadLog':['id','title','pin','time','rows','stamps'],
    'Turn':['question','answer','personality'],
    'TurnStamp':['rowId','updatedAt'],
    'Lesson':['request','correction','rule','scope'],
    'GgufNative':[], 'TokenSink':[], 'Ark':[], 'Chat':[], 'Transfer':[],
}
def parse(file):
    b=Path(file).read_bytes()
    assert b[:4]==b'dex\n', file
    def u32(o): return struct.unpack_from('<I',b,o)[0]
    def u16(o): return struct.unpack_from('<H',b,o)[0]
    def uleb(o):
        n=0; shift=0
        while True:
            v=b[o];o+=1;n|=(v&127)<<shift
            if v<128:return n,o
            shift+=7
    def string(i):
        o=u32(u32(0x3c)+4*i);_,o=uleb(o)
        return b[o:b.index(0,o)].decode('utf-8','replace')
    strings=[string(i) for i in range(u32(0x38))]
    types=[strings[u32(u32(0x44)+4*i)] for i in range(u32(0x40))]
    fields=[(types[u16(o)],strings[u32(o+4)]) for o in range(u32(0x54),u32(0x54)+u32(0x50)*8,8)]
    def proto(i):
        o=u32(0x4c)+12*i; ret=types[u32(o+4)]; pos=u32(o+8)
        return '('+(''.join(types[u16(pos+4+2*k)] for k in range(u32(pos))) if pos else '')+')'+ret
    methods=[(types[u16(o)],strings[u32(o+4)],proto(u16(o+2))) for o in range(u32(0x5c),u32(0x5c)+u32(0x58)*8,8)]
    result={}
    for o in range(u32(0x64),u32(0x64)+u32(0x60)*32,32):
        name=types[u32(o)];interfaces=u32(o+12);data=u32(o+24)
        ifaces=[types[u16(interfaces+4+2*k)] for k in range(u32(interfaces))] if interfaces else []
        fs=set(); ms=set()
        if data:
            counts=[]
            for _ in range(4): n,data=uleb(data);counts.append(n)
            for n in counts[:2]:
                idx=0
                for _ in range(n):
                    d,data=uleb(data);idx+=d;_,data=uleb(data)
                    fs.add(fields[idx][1])
            for n in counts[2:]:
                idx=0
                for _ in range(n):
                    d,data=uleb(data);idx+=d;_,data=uleb(data);_,data=uleb(data)
                    ms.add(methods[idx][1:])
        result[name]=(fs,ms,ifaces)
    return result
allclasses={}
for file in sorted(glob.glob(str(Path(sys.argv[1])/'classes*.dex'))):
    allclasses.update(parse(file))
assert allclasses, 'no dex classes'
for name,fields in required.items():
    assert cls(name) in allclasses, ('missing class',name)
    assert set(fields)<=allclasses[cls(name)][0], (name,set(fields)-allclasses[cls(name)][0])
for method in ('open','generate','reset','cancel','close'):
    assert any(n==method for n,_ in allclasses[cls('GgufNative')][1]), method
assert ('generate','(J[[BIIF'+cls('TokenSink')+')I') in allclasses[cls('GgufNative')][1], 'generate JNI signature'
assert ('onPiece','([B)Z') in allclasses[cls('TokenSink')][1]
assert any(cls('TokenSink') in interfaces and ('onPiece','([B)Z') in methods for _,methods,interfaces in allclasses.values()), 'callback implementation missing or renamed'
assert not any(name.startswith('Lcom/google/ai/edge/litert/ModelProvider') or name.startswith('Lcom/google/ai/edge/litert/ModelSelector') for name in allclasses), 'optional downloader survived R8'
print('R8 DEX verified: persisted Gson fields, exact JNI signature/callback, manifest components, optional API removal')
