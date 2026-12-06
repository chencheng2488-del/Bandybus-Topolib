import csv, re, sys

base = r"D:\JavaYY\InfWh Transplant\libraries\Topolib\topolib-adapter-forge-1.6.4"
mcp = r"C:\Users\Mccoy\AppData\Local\Temp\mcp811\conf"
srg = r"C:\Users\Mccoy\AppData\Local\Temp\mcp164srg\joined.srg"

fields = {}
methods = {}
for fn, dest in (("fields.csv", fields), ("methods.csv", methods)):
    with open(f"{mcp}\\{fn}", "r", encoding="utf-8") as f:
        r = csv.DictReader(f)
        for row in r:
            name = row["searge"]
            human = row["name"]
            if name and human and name not in dest:
                dest[name] = human

out = []
with open(srg, "r", encoding="utf-8") as f:
    for line in f:
        line = line.rstrip("\n")
        if line.startswith("CL: "):
            out.append(line)
        elif line.startswith("FD: "):
            parts = line.split()
            # FD: owner/field owner/target
            target = parts[2]
            owner, _, member = target.rpartition("/")
            human = fields.get(member)
            if human:
                target = owner + "/" + human
            out.append(f"FD: {parts[1]} {target}")
        elif line.startswith("MD: "):
            parts = line.split()
            # MD: owner/name desc owner/target desc
            target = parts[3]
            owner, _, member = target.rpartition("/")
            human = methods.get(member)
            if human:
                target = owner + "/" + human
            out.append(f"MD: {parts[1]} {parts[2]} {target} {parts[4]}")
        else:
            out.append(line)

combined = base + r"\mcp-combined.srg"
with open(combined, "w", encoding="utf-8", newline="\n") as f:
    f.write("\n".join(out) + "\n")
print("wrote", combined, "lines", len(out), "fields", len(fields), "methods", len(methods))
