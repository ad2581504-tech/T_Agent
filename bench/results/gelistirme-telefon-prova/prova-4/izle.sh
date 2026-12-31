
log -t OLCUM basla
sh /data/local/tmp/ta-baslat.sh >/dev/null 2>&1 &
S=$SECONDS; seen=0; gone=0; onay=0
while [ $((SECONDS - S)) -lt $1 ]; do
  if dumpsys activity services tr.tubitak.tagent/.app.agent.AgentTaskService | grep -q 'ServiceRecord{'; then log -t OLCUM var; seen=1; gone=0; else gone=$((gone + 1)); fi
  if dumpsys notification 2>/dev/null | grep -q 'NotificationRecord.*pkg=tr.tubitak.tagent .*id=42 '; then [ $onay = 0 ] && { log -t OLCUM onay-basla; echo ONAY; }; onay=1; else [ $onay = 1 ] && { log -t OLCUM onay-bitti; echo ONAYBITTI; }; onay=0; fi
  [ $seen = 1 ] && [ $gone -ge 4 ] && break
  [ $seen = 0 ] && [ $((SECONDS - S)) -ge 12 ] && break
done
[ $((SECONDS - S)) -ge $1 ] && log -t OLCUM sure-doldu
echo SON

