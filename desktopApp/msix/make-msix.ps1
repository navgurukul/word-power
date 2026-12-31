<#
  Packs the app folder that jpackage makes (the app plus its own Java, from createReleaseDistributable or
  createDistributable) into an MSIX for the Microsoft Store. The Store signs the MSIX itself, so this makes it
  unsigned; -TestCertPfx signs it with a test certificate, only for installing it on a test laptop.

  The MSIX is separate from the .msi that IT pushes to Sama laptops through RMS: different technology, different
  identity, and nothing here touches the .msi or its upgrade code.

  The identity (-IdentityName, -Publisher, -PublisherDisplayName) must be exactly what Partner Center shows for the
  app under Product management > Product identity, or the Store refuses the upload.

  Needs makeappx.exe (and signtool.exe for -TestCertPfx): the Windows SDK, already on GitHub's windows-latest
  runners, or the Microsoft.Windows.SDK.BuildTools NuGet package (pass its bin\<ver>\x64 folder as -SdkBin).
#>
param(
    [Parameter(Mandatory)] [string] $AppDir,       # the folder holding "<Name>.exe", app\ and runtime\
    [Parameter(Mandatory)] [string] $Exe,          # e.g. "Word Power.exe"
    [Parameter(Mandatory)] [string] $Version,      # 1.2.11 -> 1.2.11.0 (the Store wants the last part 0)
    [Parameter(Mandatory)] [string] $IdentityName,
    [Parameter(Mandatory)] [string] $Publisher,    # "CN=..."
    [Parameter(Mandatory)] [string] $PublisherDisplayName,
    [Parameter(Mandatory)] [string] $DisplayName,
    [Parameter(Mandatory)] [string] $Description,
    [Parameter(Mandatory)] [string] $Icon,         # a square PNG, 512 px or more
    [Parameter(Mandatory)] [string] $Out,          # the .msix to write
    [string] $SdkBin = "",
    [string] $TestCertPfx = ""
)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

function Find-Tool([string] $name) {
    if ($SdkBin) { return (Join-Path $SdkBin $name) }
    $t = Get-ChildItem "${env:ProgramFiles(x86)}\Windows Kits\10\bin\*\x64\$name" -ErrorAction SilentlyContinue |
        Sort-Object FullName | Select-Object -Last 1
    if (-not $t) { throw "$name not found: install the Windows SDK or pass -SdkBin" }
    return $t.FullName
}

function Save-Png([System.Drawing.Image] $src, [int] $w, [int] $h, [string] $path, [double] $scale = 1.0) {
    $bmp = New-Object System.Drawing.Bitmap $w, $h
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.Clear([System.Drawing.Color]::Transparent)
    $side = [int]([Math]::Min($w, $h) * $scale)
    $g.DrawImage($src, [int](($w - $side) / 2), [int](($h - $side) / 2), $side, $side)
    $g.Dispose(); $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
}

function Esc([string] $s) { [System.Security.SecurityElement]::Escape($s) }

if (-not (Test-Path (Join-Path $AppDir $Exe))) { throw "No $Exe in $AppDir" }
$parts = @($Version.Split('.') | ForEach-Object { [int]$_ })
while ($parts.Count -lt 3) { $parts += 0 }
$msixVersion = "{0}.{1}.{2}.0" -f $parts[0], $parts[1], $parts[2]

# Work on a copy so the build folder stays as jpackage left it.
$stage = Join-Path ([System.IO.Path]::GetTempPath()) ("msix-" + [guid]::NewGuid())
Copy-Item $AppDir $stage -Recurse
$assets = New-Item -ItemType Directory (Join-Path $stage "Assets")

$img = [System.Drawing.Image]::FromFile((Resolve-Path $Icon))
Save-Png $img 50 50 "$assets\StoreLogo.png"
Save-Png $img 44 44 "$assets\Square44x44Logo.png"
Save-Png $img 150 150 "$assets\Square150x150Logo.png"
Save-Png $img 310 150 "$assets\Wide310x150Logo.png"
# Taskbar and Start list icons without a coloured plate behind them.
foreach ($s in 16, 24, 32, 48, 256) {
    Save-Png $img $s $s "$assets\Square44x44Logo.targetsize-$($s)_altform-unplated.png"
}
$img.Dispose()

@"
<?xml version="1.0" encoding="utf-8"?>
<Package xmlns="http://schemas.microsoft.com/appx/manifest/foundation/windows10"
         xmlns:uap="http://schemas.microsoft.com/appx/manifest/uap/windows10"
         xmlns:rescap="http://schemas.microsoft.com/appx/manifest/foundation/windows10/restrictedcapabilities"
         IgnorableNamespaces="uap rescap">
  <Identity Name="$(Esc $IdentityName)" Publisher="$(Esc $Publisher)" Version="$msixVersion" ProcessorArchitecture="x64" />
  <Properties>
    <DisplayName>$(Esc $DisplayName)</DisplayName>
    <PublisherDisplayName>$(Esc $PublisherDisplayName)</PublisherDisplayName>
    <Logo>Assets\StoreLogo.png</Logo>
  </Properties>
  <Dependencies>
    <TargetDeviceFamily Name="Windows.Desktop" MinVersion="10.0.17763.0" MaxVersionTested="10.0.26100.0" />
  </Dependencies>
  <Resources>
    <Resource Language="en-us" />
  </Resources>
  <Applications>
    <Application Id="App" Executable="$(Esc $Exe)" EntryPoint="Windows.FullTrustApplication">
      <uap:VisualElements DisplayName="$(Esc $DisplayName)" Description="$(Esc $Description)" BackgroundColor="transparent"
                          Square150x150Logo="Assets\Square150x150Logo.png" Square44x44Logo="Assets\Square44x44Logo.png">
        <uap:DefaultTile Wide310x150Logo="Assets\Wide310x150Logo.png" />
      </uap:VisualElements>
    </Application>
  </Applications>
  <Capabilities>
    <Capability Name="internetClient" />
    <rescap:Capability Name="runFullTrust" />
  </Capabilities>
</Package>
"@ | Set-Content -Encoding UTF8 (Join-Path $stage "AppxManifest.xml")

New-Item -ItemType Directory -Force (Split-Path -Parent $Out) | Out-Null
if (Test-Path $Out) { Remove-Item $Out }
& (Find-Tool "makeappx.exe") pack /d $stage /p $Out /o | Out-Host
if ($LASTEXITCODE -ne 0) { throw "makeappx failed ($LASTEXITCODE)" }
Remove-Item $stage -Recurse -Force

if ($TestCertPfx) {
    & (Find-Tool "signtool.exe") sign /fd SHA256 /f $TestCertPfx $Out | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "signtool failed ($LASTEXITCODE)" }
}
Write-Host "MSIX $msixVersion -> $Out"
