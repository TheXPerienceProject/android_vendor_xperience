#!/usr/bin/env python
# Copyright (C) 2012-2013, The CyanogenMod Project
#           (C) 2017,      The LineageOS Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

from __future__ import print_function

import base64
import json
import netrc
import os
import re
import sys
try:
  # For python3
  import urllib.error
  import urllib.parse
  import urllib.request
except ImportError:
  # For python2
  import imp
  import urllib2
  import urlparse
  urllib = imp.new_module('urllib')
  urllib.error = urllib2
  urllib.parse = urlparse
  urllib.request = urllib2

from xml.etree import ElementTree

product = sys.argv[1]
default_rem = "xpe"

if len(sys.argv) > 2:
    depsonly = sys.argv[2]
else:
    depsonly = None

try:
    device = product[product.index("_") + 1:]
except:
    device = product

if not depsonly:
    print("Device %s not found. Attempting to retrieve device repository from XPerience Github (http://github.com/TheXPerienceProject)." % device)

repositories = []

try:
    authtuple = netrc.netrc().authenticators("api.github.com")

    if authtuple:
        auth_string = ('%s:%s' % (authtuple[0], authtuple[2])).encode()
        githubauth = base64.encodestring(auth_string).decode().replace('\n', '')
    else:
        githubauth = None
except:
    githubauth = None

def add_auth(githubreq):
    if githubauth:
        githubreq.add_header("Authorization","Basic %s" % githubauth)

if not depsonly:
    githubreq = urllib.request.Request("https://api.github.com/search/repositories?q=%s+user:TheXPerienceProject+in:name+fork:true" % device)
    add_auth(githubreq)
    try:
        result = json.loads(urllib.request.urlopen(githubreq).read().decode())
    except urllib.error.URLError:
        print("Failed to search GitHub")
        sys.exit()
    except ValueError:
        print("Failed to parse return data from GitHub")
        sys.exit()
    for res in result.get('items', []):
        repositories.append(res)

local_manifests = r'.repo/local_manifests'
if not os.path.exists(local_manifests): os.makedirs(local_manifests)

def exists_in_tree(lm, path):
    for child in lm.getchildren():
        if child.attrib['path'] == path:
            return True
    return False

# in-place prettyprint formatter
def indent(elem, level=0):
    i = "\n" + level*"  "
    if len(elem):
        if not elem.text or not elem.text.strip():
            elem.text = i + "  "
        if not elem.tail or not elem.tail.strip():
            elem.tail = i
        for elem in elem:
            indent(elem, level+1)
        if not elem.tail or not elem.tail.strip():
            elem.tail = i
    else:
        if level and (not elem.tail or not elem.tail.strip()):
            elem.tail = i

def get_manifest_path():
    '''Find the current manifest path
    In old versions of repo this is at .repo/manifest.xml
    In new versions, .repo/manifest.xml includes an include
    to some arbitrary file in .repo/manifests'''

    m = ElementTree.parse(".repo/manifest.xml")
    try:
        m.findall('default')[0]
        return '.repo/manifest.xml'
    except IndexError:
        return ".repo/manifests/{}".format(m.find("include").get("name"))

def get_default_revision():
    m = ElementTree.parse(".repo/manifests/xperience-default.xml")

    for d in m.findall("remote"):
        if d.get("name") == "xpe":
            r = d.get('revision')
            return r.replace('refs/heads/', '').replace('refs/tags/', '')

    return None

def get_from_manifest(devicename):
    try:
        lm = ElementTree.parse(".repo/local_manifests/roomservice.xml")
        lm = lm.getroot()
    except:
        lm = ElementTree.Element("manifest")

    for localpath in lm.findall("project"):
        if re.search("android_device_.*_%s$" % device, localpath.get("name")):
            return localpath.get("path")

    return None

def get_from_manifest_project_paths(manifest_path):
    try:
        m = ElementTree.parse(manifest_path)
        m = m.getroot()
        return [x.get('path') for x in m.findall('project')]
    except Exception:
        return []

def is_in_manifest(tag, attr, attr_value):
    # Check all local manifests to avoid overwriting user's custom files
    local_manifests_dir = '.repo/local_manifests'
    if os.path.exists(local_manifests_dir):
        for filename in os.listdir(local_manifests_dir):
            if filename.endswith('.xml'):
                try:
                    lm = ElementTree.parse(os.path.join(local_manifests_dir, filename))
                    lm = lm.getroot()
                    for localpath in lm.findall(tag):
                        if localpath.get(attr) == attr_value:
                            return True
                except:
                    pass

    # Search in main manifest, too
    try:
        lm = ElementTree.parse(get_manifest_path())
        lm = lm.getroot()
    except:
        lm = ElementTree.Element("manifest")

    for localpath in lm.findall(tag):
        if localpath.get(attr) == attr_value:
            return True

    # ... and don't forget the Xperience additions
    for manifest_file in [".repo/manifests/xpe-aosp.xml", ".repo/manifests/caf.xml", ".repo/manifests/xperience-default.xml"]:
        try:
            lm = ElementTree.parse(manifest_file)
            lm = lm.getroot()
        except:
            lm = ElementTree.Element("manifest")

        for localpath in lm.findall(tag):
            if localpath.get(attr) == attr_value:
                return True

    return False

def add_to_manifest(dependencies, fallback_branch = None):
    try:
        lm = ElementTree.parse(".repo/local_manifests/roomservice.xml")
        lm = lm.getroot()
    except:
        lm = ElementTree.Element("manifest")

    for dependency in dependencies:
        dependency_type = dependency.get('type', 'project')

        if dependency_type == 'kernel':
            include_name = f'manifests/snippets/kernel-{dependency["version"]}.xml'
            print('Checking if %s is included' % include_name)
            if is_in_manifest('include', 'name', include_name):
                print('%s already included' % include_name)
                continue

            include = ElementTree.Element('include', attrib={'name': include_name})
            print('Adding dependency include: %s' % include_name)
            lm.append(include)

        elif dependency_type == 'project':
            repo_name = dependency['repository']
            repo_target = dependency['target_path']

            # Determine remote: explicit > inferred from name > default
            if 'remote' in dependency:
                repo_remote = dependency['remote']
            elif '/' in repo_name:
                repo_remote = "github"
            else:
                repo_remote = default_rem

            # Determine full repo name
            if repo_remote == default_rem and '/' not in repo_name:
                full_repo_name = "TheXPerienceProject/%s" % repo_name
            else:
                full_repo_name = repo_name

            print('Checking if %s is fetched from %s' % (repo_target, full_repo_name))

            if is_in_manifest('project', 'path', repo_target):
                print('%s already fetched to %s' % (full_repo_name, repo_target))
                continue

            print('Adding dependency: %s -> %s' % (full_repo_name, repo_target))
            project = ElementTree.Element("project", attrib = { "path": repo_target,
                "remote": repo_remote, "name": full_repo_name })

            if 'revision' in dependency:
                project.set('revision', dependency['revision'])
            elif fallback_branch:
                print("Using fallback revision %s for %s" % (fallback_branch, repo_name))
                project.set('revision', fallback_branch)
            else:
                print("Using default revision for %s" % repo_name)

            lm.append(project)
        else:
            print('Unsupported dependency type: %s' % dependency_type)
            sys.exit(1)

    indent(lm, 0)
    raw_xml = ElementTree.tostring(lm).decode()
    raw_xml = '<?xml version="1.0" encoding="UTF-8"?>\n' + raw_xml

    f = open('.repo/local_manifests/roomservice.xml', 'w')
    f.write(raw_xml)
    f.close()

def fetch_dependencies(repo_path, fallback_branch = None):
    print('Looking for dependencies in %s' % repo_path)
    dependencies_path = repo_path + '/xpe.dependencies'
    syncable_repos = []
    verify_repos = []

    if os.path.exists(dependencies_path):
        dependencies_file = open(dependencies_path, 'r')
        dependencies = json.loads(dependencies_file.read())
        fetch_list = []

        for dependency in dependencies:
            dependency_type = dependency.get('type', 'project')

            if dependency_type == 'kernel':
                include_name = f'manifests/snippets/kernel-{dependency["version"]}.xml'
                if not is_in_manifest('include', 'name', include_name):
                    fetch_list.append(dependency)
                    # Los proyectos del snippet se sincronizan directamente
                    snippet_paths = get_from_manifest_project_paths(f'.repo/{include_name}')
                    syncable_repos += snippet_paths
                # No se añade a verify_repos porque el snippet no es un repo local

            elif dependency_type == 'project':
                path = dependency['target_path']
                # Protección: no añadir ni sincronizar si ya existe físicamente o en un manifiesto
                if not is_in_manifest('project', 'path', path) and not os.path.exists(path):
                    fetch_list.append(dependency)
                    syncable_repos.append(path)
                    verify_repos.append(path)
                else:
                    verify_repos.append(path)
            else:
                print('Unsupported dependency type: %s' % dependency_type)
                sys.exit(1)

        dependencies_file.close()

        if len(fetch_list) > 0:
            print('Adding dependencies to manifest')
            add_to_manifest(fetch_list, fallback_branch)
    else:
        print('%s has no additional dependencies.' % repo_path)

    if len(syncable_repos) > 0:
        print('Syncing dependencies')
        os.system('repo sync --force-sync %s' % ' '.join(syncable_repos))

    for deprepo in verify_repos:
        fetch_dependencies(deprepo)

def has_branch(branches, revision):
    return revision in [branch['name'] for branch in branches]

if depsonly:
    repo_path = get_from_manifest(device)
    if repo_path:
        fetch_dependencies(repo_path)
    else:
        print("Trying dependencies-only mode on a non-existing device tree?")

    sys.exit()

else:
    for repository in repositories:
        repo_name = repository['name']
        if re.match(r"^android_device_[^_]*_" + device + "$", repo_name):
            print("Found repository: %s" % repository['name'])

            manufacturer = repo_name.replace("android_device_", "").replace("_" + device, "")

            default_revision = get_default_revision()
            print("Default revision: %s" % default_revision)
            print("Checking branch info")
            githubreq = urllib.request.Request(repository['branches_url'].replace('{/branch}', ''))
            add_auth(githubreq)
            result = json.loads(urllib.request.urlopen(githubreq).read().decode())

            ## Try tags, too, since that's what releases use
            if not has_branch(result, default_revision):
                githubreq = urllib.request.Request(repository['tags_url'].replace('{/tag}', ''))
                add_auth(githubreq)
                result.extend (json.loads(urllib.request.urlopen(githubreq).read().decode()))

            repo_path = "device/%s/%s" % (manufacturer, device)
            adding = {'repository': repo_name, 'target_path': repo_path}

            fallback_branch = None
            if not has_branch(result, default_revision):
                if os.getenv('ROOMSERVICE_BRANCHES'):
                    fallbacks = list(filter(bool, os.getenv('ROOMSERVICE_BRANCHES').split(' ')))
                    for fallback in fallbacks:
                        if has_branch(result, fallback):
                            print("Using fallback branch: %s" % fallback)
                            fallback_branch = fallback
                            break

                if not fallback_branch:
                    print("Default revision %s not found in %s. Bailing." % (default_revision, repo_name))
                    print("Branches found:")
                    for branch in [branch['name'] for branch in result]:
                        print(branch)
                    print("Use the ROOMSERVICE_BRANCHES environment variable to specify a list of fallback branches.")
                    sys.exit()

            # Only add and sync if the repo doesn't already exist locally and isn't in a manifest
            if not is_in_manifest('project', 'path', repo_path) and not os.path.exists(repo_path):
                add_to_manifest([adding], fallback_branch)
                print("Syncing repository to retrieve project.")
                os.system('repo sync --force-sync %s' % repo_path)
                print("Repository synced!")
            else:
                print("Repository %s already exists locally or is in a manifest. Skipping sync to preserve local changes." % repo_path)

            fetch_dependencies(repo_path, fallback_branch)
            print("Done")
            sys.exit()

print("Repository for %s not found in the XPerience Github repository list. If this is in error, you may need to manually add it to your local_manifests/roomservice.xml." % device)
