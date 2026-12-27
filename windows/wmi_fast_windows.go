//go:build windows && amd64

package main

import (
	"bufio"
	"encoding/json"
	"errors"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"syscall"
	"time"
)

// One hidden process, one request at a time. The helper accepts only read or
// brightness-number operations for a locally discovered monitor instance.
// No command text is supplied over the pipe.
const wmiFastScript = `
$ErrorActionPreference='Stop'
[Console]::InputEncoding=[System.Text.UTF8Encoding]::new($false)
[Console]::OutputEncoding=[System.Text.UTF8Encoding]::new($false)
while ($null -ne ($line=[Console]::ReadLine())) {
 $out=$null
 $phase="preflight";$target=-1
 try {
  $p=ConvertFrom-Json -InputObject $line
  if ($p.op -ne 'read' -and $p.op -ne 'set') {throw 'bad operation'}
  $a=@(Get-CimInstance -Namespace root/WMI -ClassName WmiMonitorBrightness|Where-Object {$_.Active})
  $methods=@();try{$methods=@(Get-CimInstance -Namespace root/WMI -ClassName WmiMonitorBrightnessMethods|Where-Object {$_.Active})}catch{}
  if ($p.op -eq 'set') {
   if ($a.Count -ne 1 -or $a[0].InstanceName -cne $p.id -or [int]$p.level -lt 0 -or [int]$p.level -gt 100) {throw 'display changed'}
   $v=[int]$p.level
   $supported=@($a[0].Level|ForEach-Object {[int]$_}|Where-Object {$_ -ge 0 -and $_ -le 100})
   if($v -ge 20){$supported=@($supported|Where-Object {$_ -ge 20})}else{$supported=@($supported|Where-Object {$_ -eq $v})}
   if($p.exact -eq $true){$supported=@($supported|Where-Object {$_ -eq $v})}
   if($supported.Count -eq 0){throw 'no supported safe brightness level'}
   if ($supported -notcontains $v) {
    $v=[int]($supported|Sort-Object @{Expression={ [Math]::Abs($_-$v) }}, @{Expression={$_}}|Select-Object -First 1)
   }
   $m=@($methods|Where-Object {$_.InstanceName -ceq $p.id})
   if ($m.Count -ne 1){throw 'display changed'}
   if([int]$a[0].CurrentBrightness -ne $v){
   $target=$v
   $phase="write"
   $r=Invoke-CimMethod -InputObject $m[0] -MethodName WmiSetBrightness -Arguments @{Timeout=[uint32]0;Brightness=[byte]$v}
   # Some real WMI providers complete successfully without a ReturnValue
   # property (Sharp internal panel, observed on Windows PowerShell 5.1).
   # Missing/null is not a numeric rejection; verify the exact same monitor.
   # Explicit numeric nonzero and explicit Boolean false remain refusal.
   $rv=$null
   if($null -ne $r -and $null -ne $r.PSObject.Properties['ReturnValue']){$rv=$r.ReturnValue}
   if($null -ne $rv){
    if($rv -is [bool]){if(-not $rv){throw 'WMI write refused'}}
    elseif($rv -is [byte] -or $rv -is [sbyte] -or $rv -is [int16] -or $rv -is [uint16] -or $rv -is [int32] -or $rv -is [uint32] -or $rv -is [int64] -or $rv -is [uint64]){if($rv -ne 0){throw 'WMI write refused'}}
    else{throw 'WMI write result unknown'}
   }
   $phase="verify"
   # Drivers can update brightness asynchronously. Never repeat the write.
   $delays=@(0,40,80,160,320,400)
   foreach($delay in $delays){
    if($delay -gt 0){Start-Sleep -Milliseconds $delay}
    $a=@(Get-CimInstance -Namespace root/WMI -ClassName WmiMonitorBrightness|Where-Object {$_.Active})
    if ($a.Count -ne 1 -or $a[0].InstanceName -cne $p.id){throw 'display changed'}
    if([int]$a[0].CurrentBrightness -eq $v){break}
   }
   if([int]$a[0].CurrentBrightness -ne $v){throw 'WMI readback unconfirmed'}
   }
  }
  $rows=@($a|ForEach-Object{$instance=$_.InstanceName;[pscustomobject]@{Instance=$instance;Level=[int]$_.CurrentBrightness;Levels=@($_.Level|ForEach-Object{[int]$_});Writable=(@($methods|Where-Object {$_.InstanceName -ceq $instance}).Count -eq 1)}})
  $out=[pscustomobject]@{ok=$true;rows=$rows}
 } catch { $out=[pscustomobject]@{ok=$false;error='WMI brightness unavailable';phase=$phase;target=$target} }
 [Console]::WriteLine((ConvertTo-Json -InputObject $out -Depth 5 -Compress))
 [Console]::Out.Flush()
}
`

type wmiRequest struct {
	Op    string `json:"op"`
	ID    string `json:"id"`
	Level int    `json:"level"`
	Exact bool   `json:"exact,omitempty"`
}
type wmiAnswer struct {
	OK     bool            `json:"ok"`
	Error  string          `json:"error"`
	Rows   []wmiBrightness `json:"rows"`
	Phase  string          `json:"phase"`
	Target *int            `json:"target"`
}
type wmiPipe struct {
	cmd   *exec.Cmd
	in    io.WriteCloser
	lines chan []byte
}

var fastWMI struct {
	sync.Mutex
	p *wmiPipe
}

func stopWMILocked() {
	if p := fastWMI.p; p != nil {
		fastWMI.p = nil
		_ = p.in.Close()
		if p.cmd.Process != nil {
			_ = p.cmd.Process.Kill()
		}
		_ = p.cmd.Wait()
	}
}
func closeFastWMI() { fastWMI.Lock(); defer fastWMI.Unlock(); stopWMILocked() }
func beginWMI() (*wmiPipe, error) {
	windir := os.Getenv("SystemRoot")
	if windir == "" {
		return nil, errors.New("Windows unavailable")
	}
	cmd := exec.Command(filepath.Join(windir, "System32", "WindowsPowerShell", "v1.0", "powershell.exe"), "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", wmiFastScript)
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	in, e := cmd.StdinPipe()
	if e != nil {
		return nil, e
	}
	out, e := cmd.StdoutPipe()
	if e != nil {
		_ = in.Close()
		return nil, e
	}
	if e = cmd.Start(); e != nil {
		_ = in.Close()
		return nil, e
	}
	p := &wmiPipe{cmd: cmd, in: in, lines: make(chan []byte, 1)}
	go func() {
		defer close(p.lines)
		scanner := bufio.NewScanner(out)
		scanner.Buffer(make([]byte, 4096), 262144)
		for scanner.Scan() {
			line := append([]byte(nil), scanner.Bytes()...)
			select {
			case p.lines <- line:
			default:
				return
			}
		}
	}()
	return p, nil
}
func callFastWMI(r wmiRequest) ([]wmiBrightness, error) {
	fastWMI.Lock()
	defer fastWMI.Unlock()
	if fastWMI.p == nil {
		p, e := beginWMI()
		if e != nil {
			if r.Op == "set" {
				return nil, classifyWMIFailure092("preflight", -1)
			}
			return nil, e
		}
		fastWMI.p = p
	}
	p := fastWMI.p
	b, e := json.Marshal(r)
	if e != nil {
		return nil, e
	}
	type writeResult struct {
		n   int
		err error
	}
	done := make(chan writeResult, 1)
	go func() { n, er := p.in.Write(append(b, '\n')); done <- writeResult{n, er} }()
	timeout := 4 * time.Second
	if r.Op == "set" {
		timeout = 6 * time.Second
	}
	t := time.NewTimer(timeout)
	defer t.Stop()
	select {
	case wr := <-done:
		if wr.err != nil || wr.n != len(b)+1 {
			stopWMILocked()
			if wr.n == 0 && r.Op == "set" {
				return nil, classifyWMIFailure092("preflight", -1)
			}
			return nil, errors.New("WMI request dispatch unknown")
		}
	case <-t.C:
		stopWMILocked()
		return nil, errors.New("WMI 请求超时")
	}
	select {
	case line, ok := <-p.lines:
		if !ok {
			stopWMILocked()
			return nil, errors.New("WMI helper stopped")
		}
		var v wmiAnswer
		if json.Unmarshal([]byte(strings.TrimPrefix(string(line), "\ufeff")), &v) != nil {
			stopWMILocked()
			return nil, errors.New("WMI response invalid")
		}
		if !v.OK {
			if r.Op == "set" {
				target := -1
				if v.Target != nil {
					target = *v.Target
				}
				return nil, classifyWMIFailure092(v.Phase, target)
			}
			return nil, errors.New(v.Error)
		}
		return v.Rows, nil
	case <-t.C:
		stopWMILocked()
		return nil, errors.New("WMI 响应超时")
	}
}
