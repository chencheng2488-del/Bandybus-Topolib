@echo off
rem Forge 1.6.4 dev client launcher for Topolib GUI test.
rem Run from topolib-adapter-forge-1.6.4 directory.
setlocal
set "BASE=%~dp0"
set "JAVA_HOME=D:\Java\jdk8u504-b01"
set "CP=%BASE%libraries\net\minecraft\launchwrapper\1.8\launchwrapper-1.8.jar;%BASE%libraries\org\ow2\asm\asm-all\4.1\asm-all-4.1.jar;%BASE%libraries\net\sf\jopt-simple\jopt-simple\4.5\jopt-simple-4.5.jar;%BASE%libraries\lzma\lzma\0.0.1\lzma-0.0.1.jar;%BASE%libraries\org\scala-lang\scala-library\2.10.2\scala-library-2.10.2.jar;%BASE%libraries\org\scala-lang\scala-compiler\2.10.2\scala-compiler-2.10.2.jar;%BASE%client-libs\*;%BASE%libs\forge-1.6.4-9.11.1.1345-universal.jar;D:\GradleHome\caches\minecraft\net\minecraft\minecraft\1.6.4\minecraft-1.6.4.jar"
"%JAVA_HOME%\bin\java.exe" -Xmx2G -Dfml.ignorePatchDiscrepancies=true -Dfml.ignoreInvalidMinecraftCertificates=true -Djava.library.path="%BASE%client\natives" -cp "%CP%" net.minecraft.launchwrapper.Launch --username Dev --version 1.6.4 --gameDir "%BASE%client" --assetsDir "%BASE%client\assets" --assetIndex 1.6 --uuid 00000000000000000000000000000000 --userType legacy --server 127.0.0.1 --port 25579 --tweakClass cpw.mods.fml.common.launcher.FMLTweaker
endlocal




