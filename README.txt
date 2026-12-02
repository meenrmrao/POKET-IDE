APK BANANE KE STEPS
1. GitHub par naya repo banao. Is zip ke saare files upload karo.
   Agar .github folder upload na ho: repo me Add file > Create new file, naam likho
   .github/workflows/build.yml aur WORKFLOW-build.yml.txt ka text paste karke commit karo.
2. Actions tab > Build APK > Run workflow (push par apne aap bhi chalta hai).
3. Run complete hone par neeche Artifacts se PocketIDE-apk download karo, unzip karo, app-debug.apk install karo.

APP ME FOLDER KHOLNA
Header me folder button dabao. Pehli baar "All files access" ki permission screen aayegi: Allow karo, wapas aao, button dubara dabao.
Phir app ka folder browser khulta hai: kisi bhi folder me jao (/storage/emulated/0 se shuru) aur "Open this folder" dabao.
Saari text files padhi jati hain. AI panel me "Project analysis" ya "project" likho analysis ke liye, "find kuch" se search.
Edit karne par file seedha asli folder me save hoti hai. (Backup option: SAF picker button.)

LOCAL AI (bina API key): Termux me
  pkg install llama-cpp
  chhota coding GGUF model (Qwen2.5-Coder 0.5B ya 1.5B Q4) download karo
  llama-server -m model.gguf --port 8080
App ke AI panel me Local LLM mode chuno.
