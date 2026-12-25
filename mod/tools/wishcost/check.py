import sys, collections
sys.path.insert(0, __file__.rsplit("\\", 1)[0].rsplit("/", 1)[0])
import dataset as D
ts = D.turns()
by = collections.defaultdict(lambda: [0, 0, 0, 0, 0, 0])
for x in ts:
    a = by[(x.src, "now" if x.t >= D.SWITCH else "old", x.model)]
    for i, v in enumerate((1, x.n, x.inp, x.cached, x.out, x.inp + x.out)): a[i] += v
for k, v in by.items(): print(k, v)
print("matched", sum(1 for x in ts if x.src == "server" and x.wish), "of", sum(1 for x in ts if x.src == "server"), "wishes", len({x.wish for x in ts if x.wish}))
print("min tail", min((x.tail, x.n, str(x.t)) for x in ts if x.model in D.UNCACHED_INSTRUCTIONS), "I<table", sum(1 for x in ts if x.model in D.UNCACHED_INSTRUCTIONS and x.I < D.instructions_tokens(x.t) - 1))
import statistics as st
print("I avg legacy", st.mean(x.I for x in ts if x.src == "server" and x.t < D.SWITCH and x.model in D.UNCACHED_INSTRUCTIONS))
now = [x for x in ts if x.src == "server" and x.t >= D.SWITCH]
a = [x for x in now if x.model == "gpt-6.3-astra"]
print("now astra W", sum(x.tail for x in a), "cost", sum(x.actual.usd(x.model) for x in a), "unlogged", len(D.META["_unlogged_now"]))
