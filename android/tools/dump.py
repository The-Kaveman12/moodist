import sys
from minidump.minidumpfile import MinidumpFile
m = MinidumpFile.parse(sys.argv[1])
mods = m.modules.modules
def where(a):
    for x in mods:
        if x.baseaddress <= a < x.baseaddress + x.size: return f"{x.name.split('/')[-1]}+{a - x.baseaddress:#x}"
print("DUMP", sys.argv[1], m.sysinfo)
r = m.exception.exception_records[0]
print("EXC thread", r.ThreadId, "code", r.ExceptionRecord.ExceptionCode_raw, "at", hex(r.ExceptionRecord.ExceptionAddress), where(r.ExceptionRecord.ExceptionAddress))
rd = m.get_reader()
for t in m.threads.threads:
    if t.ThreadId != r.ThreadId: continue
    s = t.Stack; d = rd.read(s.StartOfMemoryRange, min(s.MemoryLocation.DataSize, 60000))
    n = 0
    for i in range(0, len(d) - 7, 8):
        w = where(int.from_bytes(d[i:i+8], 'little'))
        if w: print("  ", w); n += 1
        if n > 70: break
