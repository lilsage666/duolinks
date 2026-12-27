//go:build windows && amd64 && qareadonly

package main

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

// The production fixed helper is executed with shadow functions which
// respond solely with synthetic rows: neither real Get-CimInstance nor
// Invoke-CimMethod can be reached. No physical display hardware is involved.
func TestWMIReturnShape0924(t *testing.T) {
	if os.Getenv("DUOLINKS_READONLY_DEVICE_QA") != "1" {
		t.Skip("isolated mock only")
	}
	ps := filepath.Join(os.Getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0", "powershell.exe")
	for _, c := range []struct {
		name, id      string
		level, writes int
		phase         string
	}{
		{"delayed", "fake-screen", 62, 1, ""}, {"unchanged", "fake-screen", 75, 0, ""}, {"mismatch", "wrong-screen", 62, 0, "preflight"}, {"refused", "fake-screen", 62, 1, "write"}, {"unconfirmed", "fake-screen", 62, 1, "verify"},
		{"absent", "fake-screen", 62, 1, ""}, {"nullvalue", "fake-screen", 62, 1, ""}, {"nooutput", "fake-screen", 62, 1, ""},
		{"booltrue", "fake-screen", 62, 1, ""}, {"boolfalse", "fake-screen", 62, 1, "write"},
		{"absent-unconfirmed", "fake-screen", 62, 1, "verify"}, {"exception", "fake-screen", 62, 1, "write"},
		{"unknown", "fake-screen", 62, 1, "write"},
	} {
		t.Run(c.name, func(t *testing.T) {
			prefix := fmt.Sprintf(`
$script:scenario='%s'
$script:writeCount=0;$script:after=0;$script:actual=75;$script:target=-1
function Get-CimInstance {
 param($Namespace,$ClassName)
 if($Namespace -ne 'root/WMI'){throw 'unexpected mock namespace'}
 if($ClassName -eq 'WmiMonitorBrightnessMethods'){return [pscustomobject]@{Active=$true;InstanceName='fake-screen'}}
 if($ClassName -ne 'WmiMonitorBrightness'){throw 'unexpected mock class'}
 if($script:writeCount -eq 1 -and $script:scenario -in @('delayed','absent','nullvalue','nooutput','booltrue')){
  $script:after++
  if($script:after -ge 4){$script:actual=$script:target}
 }
 return [pscustomobject]@{Active=$true;InstanceName='fake-screen';CurrentBrightness=$script:actual;Level=@(0..100)}
}
function Invoke-CimMethod {
 param($InputObject,$MethodName,$Arguments)
 if($InputObject.InstanceName -ne 'fake-screen' -or $MethodName -ne 'WmiSetBrightness'){throw 'unexpected mock invocation'}
 $script:writeCount++
 $script:target=[int]$Arguments.Brightness
 if($script:scenario -eq 'refused'){return [pscustomobject]@{ReturnValue=[uint32]1}}
 if($script:scenario -in @('absent','absent-unconfirmed')){return [pscustomobject]@{PSComputerName='fixture'}}
 if($script:scenario -eq 'nullvalue'){return [pscustomobject]@{ReturnValue=$null}}
 if($script:scenario -eq 'nooutput'){return}
 if($script:scenario -eq 'booltrue'){return [pscustomobject]@{ReturnValue=$true}}
 if($script:scenario -eq 'boolfalse'){return [pscustomobject]@{ReturnValue=$false}}
 if($script:scenario -eq 'exception'){throw 'simulated method failure'}
 if($script:scenario -eq 'unknown'){return [pscustomobject]@{ReturnValue='not a documented number'}}
 return [pscustomobject]@{ReturnValue=0}
}
`, c.name)
			suffix := fmt.Sprintf("\nif($script:writeCount -ne %d){exit 91}\n", c.writes)
			ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
			defer cancel()
			cmd := exec.CommandContext(ctx, ps, "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", prefix+wmiFastScript+suffix)
			b, _ := json.Marshal(wmiRequest{Op: "set", ID: c.id, Level: c.level, Exact: true})
			cmd.Stdin = strings.NewReader(string(b) + "\n")
			out, e := cmd.Output()
			if e != nil {
				t.Fatal("isolated mocked helper returned error", e)
			}
			var v wmiAnswer
			if json.Unmarshal([]byte(strings.TrimPrefix(strings.TrimSpace(string(out)), "\ufeff")), &v) != nil {
				t.Fatal("mock helper response invalid")
			}
			if c.phase != "" {
				if v.OK || v.Phase != c.phase {
					t.Fatalf("phase not confirmed: %+v", v)
				}
				if c.phase == "verify" && (v.Target == nil || *v.Target != c.level) {
					t.Fatal("acknowledged target missing")
				}
			} else if !v.OK || len(v.Rows) != 1 || v.Rows[0].Level != c.level {
				t.Fatal("verified brightness readback missing")
			}
			t.Logf("mock phase=%s writeCalls=%d verified=%v", c.phase, c.writes, v.OK)
		})
	}
}
