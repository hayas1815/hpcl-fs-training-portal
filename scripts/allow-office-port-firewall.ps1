# Run Windows PowerShell as Administrator
New-NetFirewallRule -DisplayName "HPCL F&S Portal 8080" -Direction Inbound -Protocol TCP -LocalPort 8080 -Action Allow -Profile Domain,Private
