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
 try {
  $p=ConvertFrom-Json -InputObject $line
  if ($p.op -ne 'read' -and $p.op -ne 'set') {throw 'bad operation'}
  $a=@(Get-CimInstance -Namespace root/WMI -ClassName WmiMonitorBrightness|Where-Object {$_.Active})
  if ($p.op -eq 'set') {
   if ($a.Count -ne 1 -or $a[0].InstanceName -cne $p.id -or [int]$p.level -lt 0 -or [int]$p.level -gt 100) {throw 'display changed'}
   $v=[int]$p.level
   $supported=@($a[0].Level|ForEach-Object {[int]$_})
   if ($supported.Count -gt 0 -and $supported -notcontains $v) {
    $v=[int]($supported|Sort-Object @{Expression={ [Math]::Abs($_-$v) }}, @{Expression={$_}}|Select-Object -First 1)
   }
   $m=@(Get-CimInstance -Namespace root/WMI -ClassName WmiMonitorBrightnessMethods|Where-Object {$_.Active -and $_.InstanceName -ceq $p.id})
   if ($m.Count -ne 1){throw 'display changed'}
   $r=Invoke-CimMethod -InputObject $m[0] -MethodName WmiSetBrightness -Arguments @{Timeout=[uint32]0;Brightness=[byte]$v}
   if ($r.ReturnValue -ne 0){throw 'WMI write failed'}
   $a=@(Get-CimInstance -Namespace root/WMI -ClassName WmiMonitorBrightness|Where-Object {$_.Active})
   if ($a.Count -ne 1 -or $a[0].InstanceName -cne $p.id){throw 'display changed'}
  }
  $rows=@($a|ForEach-Object{[pscustomobject]@{Instance=$_.InstanceName;Level=[int]$_.CurrentBrightness;Levels=@($_.Level|ForEach-Object{[int]$_})}})
  $out=[pscustomobject]@{ok=$true;rows=$rows}
 } catch { $out=[pscustomobject]@{ok=$false;error='WMI brightness unavailable'} }
 [Console]::WriteLine((ConvertTo-Json -InputObject $out -Depth 5 -Compress))
 [Console]::Out.Flush()
}
`

type wmiRequest struct {
	Op    string `json:"op"`
	ID    string `json:"id"`
	Level int    `json:"level"`
}
type wmiAnswer struct {
	OK    bool            `json:"ok"`
	Error string          `json:"error"`
	Rows  []wmiBrightness `json:"rows"`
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
			return nil, e
		}
		fastWMI.p = p
	}
	p := fastWMI.p
	b, e := json.Marshal(r)
	if e != nil {
		return nil, e
	}
	done := make(chan error, 1)
	go func() { _, er := p.in.Write(append(b, '\n')); done <- er }()
	t := time.NewTimer(4 * time.Second)
	defer t.Stop()
	select {
	case e = <-done:
		if e != nil {
			stopWMILocked()
			return nil, e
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
			return nil, errors.New(v.Error)
		}
		return v.Rows, nil
	case <-t.C:
		stopWMILocked()
		return nil, errors.New("WMI 响应超时")
	}
}
