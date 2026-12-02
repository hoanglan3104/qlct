$folders = Get-ChildItem -Force 'C:\Users\ADMIN' | Where-Object { $_.PSIsContainer }
$results = @()
foreach ($f in $folders) {
    $measure = Get-ChildItem -Force -Recurse $f.FullName -File -ErrorAction SilentlyContinue | Measure-Object -Property Length -Sum
    $bytes = if ($measure.Sum) { $measure.Sum } else { 0 }
    $gb = [math]::Round($bytes / 1GB, 2)
    $results += [PSCustomObject]@{
        Folder = $f.Name
        SizeGB = $gb
        Files  = $measure.Count
    }
}
$results | Sort-Object SizeGB -Descending | Format-Table -AutoSize

