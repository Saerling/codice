# Empaqueta la app ya compilada (con su propio Java) para Fedora. Lo llama paquete/hacer-rpm.sh.
%global debug_package %{nil}
%global _binary_payload w9.zstdio
%global _build_id_links none
%global __os_install_post %{nil}
%global __requires_exclude_from ^/opt/codice/.*$
%global __provides_exclude_from ^/opt/codice/.*$

Name:           codice
Version:        %{version_codice}
Release:        1
Summary:        App para escritores de novela con un modelo local
License:        LicenseRef-Codice AND OFL-1.1 AND Apache-2.0
URL:            https://github.com/Saerling/codice
ExclusiveArch:  x86_64
Requires:       hicolor-icon-theme xdg-utils zenity libsecret hunspell hunspell-es
Requires:       libX11 libXext libXi libXrender libXtst libglvnd-glx fontconfig freetype alsa-lib
Recommends:     polkit vulkan-loader mesa-vulkan-drivers

%description
Códice reúne tu manuscrito, tus personajes y tu mundo en un solo sitio, con la Musa,
un modelo que corre en tu equipo y lee contigo sin escribir por ti. Abre los mismos
proyectos que la app de Android.

%install
mkdir -p %{buildroot}/opt %{buildroot}%{_bindir}
cp -a %{carpeta_app} %{buildroot}/opt/codice
ln -s /opt/codice/bin/codice %{buildroot}%{_bindir}/codice
install -Dm644 %{carpeta_paquete}/codice.desktop %{buildroot}%{_datadir}/applications/codice.desktop
install -Dm644 %{carpeta_paquete}/codice-mime.xml %{buildroot}%{_datadir}/mime/packages/codice.xml
install -Dm644 %{carpeta_paquete}/codice.svg %{buildroot}%{_datadir}/icons/hicolor/scalable/apps/codice.svg
install -Dm644 %{carpeta_paquete}/../src/main/resources/codice.png %{buildroot}%{_datadir}/icons/hicolor/256x256/apps/codice.png

%files
/opt/codice
%{_bindir}/codice
%{_datadir}/applications/codice.desktop
%{_datadir}/mime/packages/codice.xml
%{_datadir}/icons/hicolor/scalable/apps/codice.svg
%{_datadir}/icons/hicolor/256x256/apps/codice.png
